package com.example.data

import android.content.Context
import com.example.R
import com.example.crypto.CryptoManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BooShareRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeSpacesForUser(userId: String): Flow<List<CoupleSpace>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "spaces"
        emitAll(
            db.collection("spaces")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CoupleSpace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeMemories(spaceId: String, userId: String): Flow<List<EncryptedMemory>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "spaces/$spaceId/items"
        emitAll(
            db.collection("spaces").document(spaceId)
                .collection("items")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(EncryptedMemory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(displayName: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().ifBlank { "Partner" }.take(80)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateActiveSpaceId(spaceId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "activeSpaceId" to spaceId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createCoupleSpace(
        spaceName: String,
        creatorDisplayName: String,
        passphrase: String
    ): Result<Pair<String, ByteArray>> {
        var path = "spaces"
        return try {
            val uid = requireUserId()
            val cleanSpaceName = spaceName.trim().take(80)
            val cleanCreatorName = creatorDisplayName.trim().ifBlank { "Partner" }.take(80)
            require(cleanSpaceName.isNotEmpty()) { "Space name cannot be empty." }
            require(passphrase.trim().length >= 6) { "Passphrase must be at least 6 characters." }

            val salt = CryptoManager.generateSaltBase64()
            val derivedKey = CryptoManager.deriveKey(passphrase, salt)
            val keyCheck = CryptoManager.createKeyCheck(derivedKey)
            val inviteCode = CryptoManager.generateInviteCode()

            val spaceRef = db.collection("spaces").document()
            val inviteRef = db.collection("invites").document(inviteCode)
            val userRef = db.collection("users").document(uid)
            path = spaceRef.path

            val spacePayload = mapOf(
                "name" to cleanSpaceName,
                "creatorUid" to uid,
                "memberUids" to listOf(uid),
                "memberNames" to mapOf(uid to cleanCreatorName),
                "inviteCode" to inviteCode,
                "keySalt" to salt,
                "keyCheckCiphertext" to keyCheck.ciphertextBase64,
                "keyCheckIv" to keyCheck.ivBase64,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val invitePayload = mapOf(
                "spaceId" to spaceRef.id,
                "spaceName" to cleanSpaceName,
                "creatorUid" to uid,
                "creatorName" to cleanCreatorName,
                "keySalt" to salt,
                "keyCheckCiphertext" to keyCheck.ciphertextBase64,
                "keyCheckIv" to keyCheck.ivBase64,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val existingUser = userRef.get().await()
            val batch = db.batch()
            batch.set(spaceRef, spacePayload)
            batch.set(inviteRef, invitePayload)
            if (existingUser.exists()) {
                batch.update(
                    userRef,
                    mapOf(
                        "displayName" to cleanCreatorName,
                        "activeSpaceId" to spaceRef.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanCreatorName,
                        "activeSpaceId" to spaceRef.id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(spaceRef.id to derivedKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinCoupleSpace(
        inviteCodeInput: String,
        passphrase: String,
        joinerDisplayName: String
    ): Result<Pair<String, ByteArray>> {
        val code = inviteCodeInput.trim().uppercase().replace(" ", "").replace("-", "")
        var path = "invites/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 6..12 && code.matches(Regex("^[A-Z0-9]+$"))) {
                "Enter a valid invite code (6–12 letters or numbers)."
            }
            require(passphrase.trim().length >= 6) { "Enter the shared secret passphrase." }

            val inviteSnap = db.collection("invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Invite code not found. Double-check with your partner."))
            }
            val invite = inviteSnap.toObject(SpaceInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Unable to read invite."))

            if (!invite.active) {
                return Result.failure(IllegalStateException("This couple invite has already been paired."))
            }
            if (invite.creatorUid == uid) {
                return Result.failure(IllegalStateException("You already created this space."))
            }

            // Verify shared passphrase locally BEFORE joining
            val derivedKey = CryptoManager.deriveKey(passphrase, invite.keySalt)
            val verified = CryptoManager.verifyKeyCheck(
                derivedKey,
                invite.keyCheckCiphertext,
                invite.keyCheckIv
            )
            if (!verified) {
                return Result.failure(IllegalArgumentException("Incorrect secret passphrase. Encryption key could not be verified."))
            }

            val cleanJoinerName = joinerDisplayName.trim().ifBlank { "Partner" }.take(80)
            val spaceRef = db.collection("spaces").document(invite.spaceId)
            val inviteRef = db.collection("invites").document(code)
            val userRef = db.collection("users").document(uid)
            path = spaceRef.path

            val existingUser = userRef.get().await()
            val batch = db.batch()
            batch.update(
                spaceRef,
                mapOf(
                    "memberUids" to listOf(invite.creatorUid, uid),
                    "memberNames" to mapOf(
                        invite.creatorUid to invite.creatorName,
                        uid to cleanJoinerName
                    ),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                inviteRef,
                mapOf(
                    "active" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (existingUser.exists()) {
                batch.update(
                    userRef,
                    mapOf(
                        "displayName" to cleanJoinerName,
                        "activeSpaceId" to invite.spaceId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanJoinerName,
                        "activeSpaceId" to invite.spaceId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(invite.spaceId to derivedKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addEncryptedMemory(
        space: CoupleSpace,
        senderName: String,
        type: MemoryType,
        payload: MemoryPayload,
        spaceKey: ByteArray
    ): Result<String> {
        var path = "spaces/${space.id}/items"
        return try {
            val uid = requireUserId()
            require(uid in space.memberUids) { "You are not a member of this couple space." }

            val json = PayloadCodec.encode(payload)
            val encrypted = CryptoManager.encryptString(json, spaceKey)
            require(encrypted.ciphertextBase64.length <= 750_000) {
                "Encrypted item exceeds size limit. Please choose a smaller photo."
            }

            val docRef = db.collection("spaces").document(space.id).collection("items").document()
            path = docRef.path

            val writeMap = mapOf(
                "type" to type.name,
                "senderUid" to uid,
                "senderName" to senderName.trim().ifBlank { "Partner" }.take(80),
                "memberUids" to space.memberUids,
                "ciphertext" to encrypted.ciphertextBase64,
                "iv" to encrypted.ivBase64,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(writeMap).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReactionOrPin(
        spaceId: String,
        itemId: String,
        reaction: String?,
        pinned: Boolean
    ): Result<Unit> {
        val path = "spaces/$spaceId/items/$itemId"
        return try {
            requireUserId()
            require(itemId.isNotBlank()) { "Memory ID cannot be blank." }
            val updates = mutableMapOf<String, Any>(
                "pinned" to pinned,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (reaction != null) {
                updates["reaction"] = reaction.take(16)
            }
            db.collection("spaces").document(spaceId)
                .collection("items").document(itemId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncMembershipForItems(space: CoupleSpace, itemsToSync: List<String>): Result<Unit> {
        if (itemsToSync.isEmpty()) return Result.success(Unit)
        val path = "spaces/${space.id}/items"
        return try {
            requireUserId()
            val batch = db.batch()
            itemsToSync.take(400).forEach { itemId ->
                val ref = db.collection("spaces").document(space.id).collection("items").document(itemId)
                batch.update(
                    ref,
                    mapOf(
                        "memberUids" to space.memberUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(spaceId: String, itemId: String): Result<Unit> {
        val path = "spaces/$spaceId/items/$itemId"
        return try {
            requireUserId()
            db.collection("spaces").document(spaceId)
                .collection("items").document(itemId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(
        error: Throwable,
        uid: String,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
