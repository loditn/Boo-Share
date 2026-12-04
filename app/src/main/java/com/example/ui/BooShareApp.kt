package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOutUser
import com.example.crypto.KeyStoreKeyVault
import com.example.data.BooShareRepository
import com.example.data.MemoryType
import com.example.viewmodel.BooShareUiState
import com.example.viewmodel.BooShareViewModel
import com.example.widget.WidgetSnapshotStore
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class MainTab(val index: Int) {
    MEMORIES(0),
    CALENDAR(1),
    VAULT(2)
}

@Composable
fun BooShareApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")
            ?: "Partner"
        // Key by uid so signing out or switching Google accounts tears down & recreates state cleanly
        key(uid) {
            AuthenticatedBooShareShell(
                currentUserId = uid,
                initialDisplayName = displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedBooShareShell(
    currentUserId: String,
    initialDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: BooShareViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                BooShareViewModel(
                    repository = BooShareRepository(db),
                    keyVault = KeyStoreKeyVault(app),
                    widgetStore = WidgetSnapshotStore(app),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val selectedMemoryId by viewModel.selectedMemoryId.collectAsStateWithLifecycle()
    val widgetSnapshot by viewModel.widgetSnapshot.collectAsStateWithLifecycle()
    val partnerOnlyWidget by viewModel.partnerOnlyWidget.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTabIndex by rememberSaveable { mutableIntStateOf(MainTab.MEMORIES.index) }
    var showComposeSheet by remember { mutableStateOf(false) }
    var composeInitialType by remember { mutableStateOf(MemoryType.NOTE) }
    var localSnackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeStatusMessage()
        }
    }

    LaunchedEffect(localSnackMessage) {
        localSnackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            localSnackMessage = null
        }
    }

    val performSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeAuthSignOut = { viewModel.prepareSignOut() }
        )
    }

    when (val state = uiState) {
        is BooShareUiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Opening your private vault...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is BooShareUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Connection Issue",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { viewModel.retryConnection() }) {
                        Text("Retry")
                    }
                }
            }
        }

        is BooShareUiState.NeedsSpaceSetup -> {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { _ ->
                SpaceSetupScreen(
                    defaultDisplayName = initialDisplayName,
                    isBusy = isBusy,
                    onCreateSpace = { spaceName, myName, passphrase ->
                        viewModel.createSpace(spaceName, myName, passphrase)
                    },
                    onJoinSpace = { code, passphrase, myName ->
                        viewModel.joinSpace(code, passphrase, myName)
                    },
                    onSignOut = performSignOut
                )
            }
        }

        is BooShareUiState.NeedsUnlock -> {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { _ ->
                UnlockVaultScreen(
                    space = state.space,
                    isBusy = isBusy,
                    onUnlock = { passphrase -> viewModel.unlockSpace(passphrase) },
                    onSignOut = performSignOut
                )
            }
        }

        is BooShareUiState.Ready -> {
            val selectedMemory = remember(state.memories, selectedMemoryId) {
                selectedMemoryId?.let { id -> state.memories.firstOrNull { it.id == id } }
            }

            if (selectedMemory != null) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { _ ->
                    MemoryDetailScreen(
                        memory = selectedMemory,
                        isMine = selectedMemory.senderUid == currentUserId,
                        onBack = { viewModel.closeMemoryDetail() },
                        onReact = { emoji -> viewModel.setReaction(selectedMemory, emoji) },
                        onTogglePin = { viewModel.togglePin(selectedMemory) },
                        onFeatureOnWidget = { viewModel.featureOnHomeWidget(selectedMemory) },
                        onDelete = { viewModel.deleteMemory(selectedMemory) },
                        onNotify = { msg -> localSnackMessage = msg }
                    )
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.safeDrawing,
                        floatingActionButton = {
                            if (activeTabIndex != MainTab.VAULT.index) {
                                ExtendedFloatingActionButton(
                                    onClick = {
                                        composeInitialType = if (activeTabIndex == MainTab.CALENDAR.index) {
                                            MemoryType.EVENT
                                        } else {
                                            MemoryType.NOTE
                                        }
                                        showComposeSheet = true
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = stringResource(R.string.cd_share_memory)
                                        )
                                    },
                                    text = {
                                        Text(
                                            if (activeTabIndex == MainTab.CALENDAR.index) "Plan Date" else "Share"
                                        )
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("fab_share_memory")
                                )
                            }
                        },
                        bottomBar = {
                            if (!useNavRail) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                ) {
                                    NavigationBarItem(
                                        selected = activeTabIndex == MainTab.MEMORIES.index,
                                        onClick = { activeTabIndex = MainTab.MEMORIES.index },
                                        icon = {
                                            Icon(
                                                imageVector = if (activeTabIndex == MainTab.MEMORIES.index) {
                                                    Icons.Filled.AutoStories
                                                } else {
                                                    Icons.Outlined.AutoStories
                                                },
                                                contentDescription = stringResource(R.string.tab_memories)
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_memories)) },
                                        modifier = Modifier.testTag("nav_tab_memories")
                                    )
                                    NavigationBarItem(
                                        selected = activeTabIndex == MainTab.CALENDAR.index,
                                        onClick = { activeTabIndex = MainTab.CALENDAR.index },
                                        icon = {
                                            Icon(
                                                imageVector = if (activeTabIndex == MainTab.CALENDAR.index) {
                                                    Icons.Filled.CalendarMonth
                                                } else {
                                                    Icons.Outlined.CalendarMonth
                                                },
                                                contentDescription = stringResource(R.string.tab_calendar)
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_calendar)) },
                                        modifier = Modifier.testTag("nav_tab_calendar")
                                    )
                                    NavigationBarItem(
                                        selected = activeTabIndex == MainTab.VAULT.index,
                                        onClick = { activeTabIndex = MainTab.VAULT.index },
                                        icon = {
                                            Icon(
                                                imageVector = if (activeTabIndex == MainTab.VAULT.index) {
                                                    Icons.Filled.Lock
                                                } else {
                                                    Icons.Outlined.Lock
                                                },
                                                contentDescription = stringResource(R.string.tab_vault)
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_vault)) },
                                        modifier = Modifier.testTag("nav_tab_vault")
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useNavRail) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier.fillMaxHeight()
                                ) {
                                    NavigationRailItem(
                                        selected = activeTabIndex == MainTab.MEMORIES.index,
                                        onClick = { activeTabIndex = MainTab.MEMORIES.index },
                                        icon = {
                                            Icon(
                                                if (activeTabIndex == MainTab.MEMORIES.index) Icons.Filled.AutoStories else Icons.Outlined.AutoStories,
                                                contentDescription = stringResource(R.string.tab_memories)
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_memories)) }
                                    )
                                    NavigationRailItem(
                                        selected = activeTabIndex == MainTab.CALENDAR.index,
                                        onClick = { activeTabIndex = MainTab.CALENDAR.index },
                                        icon = {
                                            Icon(
                                                if (activeTabIndex == MainTab.CALENDAR.index) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth,
                                                contentDescription = stringResource(R.string.tab_calendar)
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_calendar)) }
                                    )
                                    NavigationRailItem(
                                        selected = activeTabIndex == MainTab.VAULT.index,
                                        onClick = { activeTabIndex = MainTab.VAULT.index },
                                        icon = {
                                            Icon(
                                                if (activeTabIndex == MainTab.VAULT.index) Icons.Filled.Lock else Icons.Outlined.Lock,
                                                contentDescription = stringResource(R.string.tab_vault)
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_vault)) }
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                val contentModifier = Modifier.widthIn(max = 680.dp)
                                when (activeTabIndex) {
                                    MainTab.MEMORIES.index -> TimelineScreen(
                                        space = state.space,
                                        partnerName = state.partnerName,
                                        currentUserId = currentUserId,
                                        memories = state.memories,
                                        selectedFilter = selectedFilter,
                                        onSelectFilter = { viewModel.selectFilter(it) },
                                        onOpenMemory = { viewModel.openMemoryDetail(it.id) },
                                        onReact = { mem, emoji -> viewModel.setReaction(mem, emoji) },
                                        onGoToVaultInvite = { activeTabIndex = MainTab.VAULT.index },
                                        modifier = contentModifier
                                    )

                                    MainTab.CALENDAR.index -> CalendarScreen(
                                        memories = state.memories,
                                        onOpenMemory = { viewModel.openMemoryDetail(it.id) },
                                        onAddEventClick = {
                                            composeInitialType = MemoryType.EVENT
                                            showComposeSheet = true
                                        },
                                        modifier = contentModifier
                                    )

                                    else -> VaultAndWidgetScreen(
                                        space = state.space,
                                        partnerName = state.partnerName,
                                        myDisplayName = state.myDisplayName,
                                        safetyFingerprint = state.safetyFingerprint,
                                        widgetSnapshot = widgetSnapshot,
                                        partnerOnlyWidget = partnerOnlyWidget,
                                        onTogglePartnerOnlyWidget = { viewModel.setPartnerOnlyWidget(it) },
                                        onNotify = { msg -> localSnackMessage = msg },
                                        onSignOut = performSignOut,
                                        modifier = contentModifier
                                    )
                                }
                            }
                        }
                    }

                    if (showComposeSheet) {
                        ComposeMemorySheet(
                            initialType = composeInitialType,
                            isBusy = isBusy,
                            onDismiss = { showComposeSheet = false },
                            onSendPhoto = { uri, caption, loc ->
                                viewModel.sendPhoto(context, uri, caption, loc)
                            },
                            onSendNote = { title, body, mood ->
                                viewModel.sendNote(title, body, mood)
                            },
                            onSendLink = { title, url, comment ->
                                viewModel.sendLink(title, url, comment)
                            },
                            onSendEvent = { title, startMs, endMs, loc, notes, allDay ->
                                viewModel.sendEvent(title, startMs, endMs, loc, notes, allDay)
                            }
                        )
                    }
                }
            }
        }
    }
}
