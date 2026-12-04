package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.CryptoManager
import com.example.crypto.KeyStoreKeyVault
import com.example.crypto.PhotoEncoder
import com.example.data.BooShareRepository
import com.example.data.CoupleSpace
import com.example.data.DecryptedMemory
import com.example.data.MemoryPayload
import com.example.data.MemoryType
import com.example.data.PayloadCodec
import com.example.data.sanitizeWebUrl
import com.example.widget.WidgetDisplaySnapshot
import com.example.widget.WidgetSnapshotStore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BooShareUiState {
    data object Loading : BooShareUiState
    data object NeedsSpaceSetup : BooShareUiState
    data class NeedsUnlock(val space: CoupleSpace) : BooShareUiState
    data class Ready(
        val space: CoupleSpace,
        val safetyFingerprint: String,
        val memories: List<DecryptedMemory>,
        val partnerName: String?,
        val myDisplayName: String
    ) : BooShareUiState
    data class Error(val message: String) : BooShareUiState
}

class BooShareViewModel(
    private val repository: BooShareRepository,
    private val keyVault: KeyStoreKeyVault,
    private val widgetStore: WidgetSnapshotStore,
    val currentUserId: String,
    private val initialDisplayName: String
) : ViewModel() {

    private val _uiState = MutableStateFlow<BooShareUiState>(BooShareUiState.Loading)
    val uiState: StateFlow<BooShareUiState> = _uiState.asStateFlow()

    private val _selectedFilter = MutableStateFlow<MemoryType?>(null)
    val selectedFilter: StateFlow<MemoryType?> = _selectedFilter.asStateFlow()

    private val _selectedMemoryId = MutableStateFlow<String?>(null)
    val selectedMemoryId: StateFlow<String?> = _selectedMemoryId.asStateFlow()

    private val _widgetSnapshot = MutableStateFlow<WidgetDisplaySnapshot?>(widgetStore.loadSnapshot())
    val widgetSnapshot: StateFlow<WidgetDisplaySnapshot?> = _widgetSnapshot.asStateFlow()

    private val _partnerOnlyWidget = MutableStateFlow(widgetStore.isPartnerOnlyPreferred())
    val partnerOnlyWidget: StateFlow<Boolean> = _partnerOnlyWidget.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var activeSpace: CoupleSpace? = null
    private var activeKey: ByteArray? = null
    private var spacesJob: Job? = null
    private var memoriesJob: Job? = null
    private var observedSpaceId: String? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(initialDisplayName)
        }
        startObservingSpaces()
    }

    private fun startObservingSpaces() {
        spacesJob?.cancel()
        spacesJob = viewModelScope.launch {
            repository.observeSpacesForUser(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing spaces", rootError)
                    _uiState.value = BooShareUiState.Error(
                        rootError.message ?: "Unable to load your private space."
                    )
                }
                .collect { spaces ->
                    val space = spaces.firstOrNull()
                    if (space == null) {
                        stopObservingMemories()
                        activeSpace = null
                        activeKey = null
                        _uiState.value = BooShareUiState.NeedsSpaceSetup
                    } else {
                        handleSpaceUpdate(space)
                    }
                }
        }
    }

    private fun handleSpaceUpdate(space: CoupleSpace) {
        activeSpace = space
        val existingKey = activeKey?.takeIf {
            CryptoManager.verifyKeyCheck(it, space.keyCheckCiphertext, space.keyCheckIv)
        } ?: keyVault.loadSpaceKey(space.id)?.takeIf {
            CryptoManager.verifyKeyCheck(it, space.keyCheckCiphertext, space.keyCheckIv)
        }

        if (existingKey == null) {
            stopObservingMemories()
            activeKey = null
            _uiState.value = BooShareUiState.NeedsUnlock(space)
            return
        }

        activeKey = existingKey
        val fingerprint = CryptoManager.computeSafetyFingerprint(existingKey)
        val partnerUid = space.memberUids.firstOrNull { it != currentUserId }
        val partnerName = partnerUid?.let { space.memberNames[it] }
        val myName = space.memberNames[currentUserId] ?: initialDisplayName

        val currentReady = _uiState.value as? BooShareUiState.Ready
        if (currentReady != null && currentReady.space.id == space.id) {
            _uiState.value = currentReady.copy(
                space = space,
                partnerName = partnerName,
                myDisplayName = myName
            )
            // Backfill partner membership on any older items if partner just joined
            maybeSyncPartnerMembership(space, currentReady.memories)
        } else {
            _uiState.value = BooShareUiState.Ready(
                space = space,
                safetyFingerprint = fingerprint,
                memories = emptyList(),
                partnerName = partnerName,
                myDisplayName = myName
            )
        }

        if (observedSpaceId != space.id) {
            startObservingMemories(space, existingKey)
        }
    }

    private fun startObservingMemories(space: CoupleSpace, keyBytes: ByteArray) {
        stopObservingMemories()
        observedSpaceId = space.id
        memoriesJob = viewModelScope.launch {
            repository.observeMemories(space.id, currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing memories", rootError)
                    _statusMessage.value = rootError.message ?: "Failed to sync encrypted memories."
                }
                .collect { encryptedList ->
                    val decrypted = withContext(Dispatchers.Default) {
                        encryptedList.mapNotNull { item ->
                            try {
                                val type = MemoryType.fromRaw(item.type)
                                val plainJson = CryptoManager.decryptString(item.ciphertext, item.iv, keyBytes)
                                val payload = PayloadCodec.decode(type, plainJson)
                                DecryptedMemory(
                                    id = item.id,
                                    type = type,
                                    senderUid = item.senderUid,
                                    senderName = item.senderName,
                                    memberUids = item.memberUids,
                                    payload = payload,
                                    pinned = item.pinned,
                                    reaction = item.reaction?.takeIf { it.isNotBlank() },
                                    createdAt = item.createdAt,
                                    updatedAt = item.updatedAt
                                )
                            } catch (e: Exception) {
                                Log.w(TAG, "Skipping undecryptable memory ${item.id}", e)
                                null
                            }
                        }.sortedByDescending { it.sortTimeMs }
                    }

                    val latestSpace = activeSpace ?: space
                    val partnerUid = latestSpace.memberUids.firstOrNull { it != currentUserId }
                    val partnerName = partnerUid?.let { latestSpace.memberNames[it] }
                    val myName = latestSpace.memberNames[currentUserId] ?: initialDisplayName
                    val fingerprint = CryptoManager.computeSafetyFingerprint(keyBytes)

                    _uiState.value = BooShareUiState.Ready(
                        space = latestSpace,
                        safetyFingerprint = fingerprint,
                        memories = decrypted,
                        partnerName = partnerName,
                        myDisplayName = myName
                    )

                    maybeSyncPartnerMembership(latestSpace, decrypted)

                    val snapshot = withContext(Dispatchers.IO) {
                        widgetStore.updateFromMemories(
                            spaceName = latestSpace.name,
                            currentUserId = currentUserId,
                            memories = decrypted
                        )
                    }
                    _widgetSnapshot.value = snapshot
                }
        }
    }

    private fun maybeSyncPartnerMembership(space: CoupleSpace, memories: List<DecryptedMemory>) {
        if (space.memberUids.size < 2) return
        val staleIds = memories
            .filter { it.memberUids.size < space.memberUids.size }
            .map { it.id }
        if (staleIds.isNotEmpty()) {
            viewModelScope.launch {
                repository.syncMembershipForItems(space, staleIds)
            }
        }
    }

    private fun stopObservingMemories() {
        memoriesJob?.cancel()
        memoriesJob = null
        observedSpaceId = null
    }

    fun createSpace(spaceName: String, myDisplayName: String, passphrase: String) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.Default) {
                repository.createCoupleSpace(spaceName, myDisplayName, passphrase)
            }
            _isBusy.value = false
            result.onSuccess { (spaceId, keyBytes) ->
                keyVault.saveSpaceKey(spaceId, keyBytes)
                activeKey = keyBytes
                _statusMessage.value = "Encrypted space created! Share your invite code & passphrase with your partner."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not create space."
            }
        }
    }

    fun joinSpace(inviteCode: String, passphrase: String, myDisplayName: String) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.Default) {
                repository.joinCoupleSpace(inviteCode, passphrase, myDisplayName)
            }
            _isBusy.value = false
            result.onSuccess { (spaceId, keyBytes) ->
                keyVault.saveSpaceKey(spaceId, keyBytes)
                activeKey = keyBytes
                _statusMessage.value = "Paired and unlocked with end-to-end encryption!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not join space."
            }
        }
    }

    fun unlockSpace(passphrase: String) {
        val space = activeSpace ?: return
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val derived = withContext(Dispatchers.Default) {
                val key = CryptoManager.deriveKey(passphrase, space.keySalt)
                val ok = CryptoManager.verifyKeyCheck(key, space.keyCheckCiphertext, space.keyCheckIv)
                if (ok) key else null
            }
            _isBusy.value = false
            if (derived != null) {
                keyVault.saveSpaceKey(space.id, derived)
                activeKey = derived
                handleSpaceUpdate(space)
                _statusMessage.value = "Vault unlocked on this device."
            } else {
                _statusMessage.value = "Incorrect secret passphrase. Try again."
            }
        }
    }

    fun sendPhoto(context: Context, uri: Uri, caption: String, locationLabel: String) {
        val state = _uiState.value as? BooShareUiState.Ready ?: return
        val key = activeKey ?: return
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val encoded = withContext(Dispatchers.IO) {
                PhotoEncoder.encodeUriToBase64Jpeg(context, uri)
            }
            if (encoded == null) {
                _isBusy.value = false
                _statusMessage.value = "Could not read selected photo."
                return@launch
            }
            val payload = MemoryPayload.Photo(
                caption = caption.trim(),
                photoBase64 = encoded,
                locationLabel = locationLabel.trim()
            )
            val result = withContext(Dispatchers.Default) {
                repository.addEncryptedMemory(
                    space = state.space,
                    senderName = state.myDisplayName,
                    type = MemoryType.PHOTO,
                    payload = payload,
                    spaceKey = key
                )
            }
            _isBusy.value = false
            result.onSuccess {
                _statusMessage.value = "Encrypted photo shared!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to share photo."
            }
        }
    }

    fun sendNote(title: String, body: String, moodTag: String) {
        val state = _uiState.value as? BooShareUiState.Ready ?: return
        val key = activeKey ?: return
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanBody.isEmpty()) {
            _statusMessage.value = "Write a note before sending."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val payload = MemoryPayload.Note(
                title = cleanTitle.ifEmpty { "Little Note" },
                body = cleanBody,
                moodTag = moodTag.trim().ifEmpty { "Love Note" }
            )
            val result = withContext(Dispatchers.Default) {
                repository.addEncryptedMemory(
                    space = state.space,
                    senderName = state.myDisplayName,
                    type = MemoryType.NOTE,
                    payload = payload,
                    spaceKey = key
                )
            }
            _isBusy.value = false
            result.onSuccess {
                _statusMessage.value = "Encrypted note sent!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to send note."
            }
        }
    }

    fun sendLink(title: String, rawUrl: String, comment: String) {
        val state = _uiState.value as? BooShareUiState.Ready ?: return
        val key = activeKey ?: return
        val safeUrl = sanitizeWebUrl(rawUrl)
        if (safeUrl == null) {
            _statusMessage.value = "Please enter a valid web link (https://...)."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val payload = MemoryPayload.Link(
                title = title.trim().ifEmpty { safeUrl },
                url = safeUrl,
                comment = comment.trim()
            )
            val result = withContext(Dispatchers.Default) {
                repository.addEncryptedMemory(
                    space = state.space,
                    senderName = state.myDisplayName,
                    type = MemoryType.LINK,
                    payload = payload,
                    spaceKey = key
                )
            }
            _isBusy.value = false
            result.onSuccess {
                _statusMessage.value = "Encrypted link shared!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to share link."
            }
        }
    }

    fun sendEvent(
        title: String,
        startEpochMs: Long,
        endEpochMs: Long,
        location: String,
        notes: String,
        allDay: Boolean
    ) {
        val state = _uiState.value as? BooShareUiState.Ready ?: return
        val key = activeKey ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            _statusMessage.value = "Give your calendar event a title."
            return
        }
        val normalizedEnd = if (endEpochMs >= startEpochMs) endEpochMs else startEpochMs + 3_600_000L
        viewModelScope.launch {
            _isBusy.value = true
            val payload = MemoryPayload.Event(
                title = cleanTitle,
                startEpochMs = startEpochMs,
                endEpochMs = normalizedEnd,
                location = location.trim(),
                notes = notes.trim(),
                allDay = allDay
            )
            val result = withContext(Dispatchers.Default) {
                repository.addEncryptedMemory(
                    space = state.space,
                    senderName = state.myDisplayName,
                    type = MemoryType.EVENT,
                    payload = payload,
                    spaceKey = key
                )
            }
            _isBusy.value = false
            result.onSuccess {
                _statusMessage.value = "Shared calendar event added!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to add event."
            }
        }
    }

    fun setReaction(memory: DecryptedMemory, emoji: String) {
        val state = _uiState.value as? BooShareUiState.Ready ?: return
        val nextReaction = if (memory.reaction == emoji) "" else emoji
        viewModelScope.launch {
            repository.updateReactionOrPin(
                spaceId = state.space.id,
                itemId = memory.id,
                reaction = nextReaction,
                pinned = memory.pinned
            ).onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to update reaction."
            }
        }
    }

    fun togglePin(memory: DecryptedMemory) {
        val state = _uiState.value as? BooShareUiState.Ready ?: return
        viewModelScope.launch {
            repository.updateReactionOrPin(
                spaceId = state.space.id,
                itemId = memory.id,
                reaction = memory.reaction,
                pinned = !memory.pinned
            ).onSuccess {
                _statusMessage.value = if (!memory.pinned) "Pinned as a favorite memory" else "Unpinned memory"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to update pin."
            }
        }
    }

    fun featureOnHomeWidget(memory: DecryptedMemory) {
        val state = _uiState.value as? BooShareUiState.Ready ?: return
        if (memory.type != MemoryType.PHOTO && memory.type != MemoryType.NOTE) {
            _statusMessage.value = "Home screen widget displays photos or notes."
            return
        }
        viewModelScope.launch {
            val snap = withContext(Dispatchers.IO) {
                widgetStore.updateFromMemories(
                    spaceName = state.space.name,
                    currentUserId = currentUserId,
                    memories = state.memories,
                    explicitPinMemory = memory
                )
            }
            _widgetSnapshot.value = snap
            _statusMessage.value = "Updated your Boo Share home screen widget!"
        }
    }

    fun setPartnerOnlyWidget(partnerOnly: Boolean) {
        _partnerOnlyWidget.value = partnerOnly
        widgetStore.setPartnerOnlyPreferred(partnerOnly)
        val state = _uiState.value as? BooShareUiState.Ready ?: return
        viewModelScope.launch {
            val snap = withContext(Dispatchers.IO) {
                widgetStore.updateFromMemories(
                    spaceName = state.space.name,
                    currentUserId = currentUserId,
                    memories = state.memories
                )
            }
            _widgetSnapshot.value = snap
        }
    }

    fun deleteMemory(memory: DecryptedMemory) {
        val state = _uiState.value as? BooShareUiState.Ready ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteMemory(state.space.id, memory.id)
            _isBusy.value = false
            result.onSuccess {
                if (_selectedMemoryId.value == memory.id) {
                    _selectedMemoryId.value = null
                }
                _statusMessage.value = "Memory deleted."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not delete memory."
            }
        }
    }

    fun selectFilter(type: MemoryType?) {
        _selectedFilter.value = type
    }

    fun openMemoryDetail(memoryId: String) {
        _selectedMemoryId.value = memoryId
    }

    fun closeMemoryDetail() {
        _selectedMemoryId.value = null
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }

    fun retryConnection() {
        _uiState.value = BooShareUiState.Loading
        startObservingSpaces()
    }

    fun prepareSignOut() {
        spacesJob?.cancel()
        stopObservingMemories()
        activeKey = null
        widgetStore.clearSnapshot()
    }

    override fun onCleared() {
        super.onCleared()
        spacesJob?.cancel()
        stopObservingMemories()
    }

    private companion object {
        const val TAG = "BooShareVM"
    }
}
