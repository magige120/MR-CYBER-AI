package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.example.ai.FirebaseGeminiProvider
import com.example.core.NetworkMonitor
import com.example.core.configureAppCheck
import com.example.data.PreferencesRepository
import com.example.data.UserWorkspaceRepository
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.ui.auth.AuthScreen
import com.example.ui.components.CyberAiMark
import com.example.ui.navigation.AppDestination
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ModulesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.MrCyberAiTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val prefsRepo = remember(context) { PreferencesRepository(context.applicationContext) }
            val themeMode by prefsRepo.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.DARK)

            MrCyberAiTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    MrCyberAiRoot(prefsRepo = prefsRepo)
                }
            }
        }
    }
}

@Composable
private fun MrCyberAiRoot(prefsRepo: PreferencesRepository) {
    val auth = remember { Firebase.auth }
    val currentUser by remember(auth) { auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedWorkspace(
                userId = user.uid,
                displayName = user.displayName.orEmpty(),
                email = user.email.orEmpty(),
                prefsRepo = prefsRepo,
            )
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    userId: String,
    displayName: String,
    email: String,
    prefsRepo: PreferencesRepository,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(
                    currentUserId = userId,
                    currentUserDisplayName = displayName,
                    repository = UserWorkspaceRepository(db),
                    aiProvider = FirebaseGeminiProvider(),
                    preferencesRepository = prefsRepo,
                    networkMonitor = NetworkMonitor(app),
                )
            }
        },
    )

    val conversationsState by viewModel.conversations.collectAsStateWithLifecycle()
    val messagesState by viewModel.messages.collectAsStateWithLifecycle()
    val selectedConversationId by viewModel.selectedConversationId.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val knowledgeState by viewModel.knowledgeEntries.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasks.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val defaultLanguageMode by viewModel.defaultLanguageMode.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.CHAT) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    // Back from secondary tabs returns cleanly to Chat
    if (currentDestination != AppDestination.CHAT) {
        BackHandler {
            currentDestination = AppDestination.CHAT
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        val screenContent: @Composable (Modifier) -> Unit = { contentModifier ->
            when (currentDestination) {
                AppDestination.CHAT -> ChatScreen(
                    conversationsState = conversationsState,
                    messagesState = messagesState,
                    selectedConversationId = selectedConversationId,
                    generationState = generationState,
                    defaultLanguageMode = defaultLanguageMode,
                    isOnline = isOnline,
                    onSelectConversation = viewModel::selectConversation,
                    onCreateConversation = viewModel::createNewConversation,
                    onRenameConversation = viewModel::renameConversation,
                    onDeleteConversation = viewModel::deleteConversation,
                    onLanguageChange = viewModel::setConversationLanguage,
                    onSendMessage = { prompt -> viewModel.sendMessage(prompt, isRetry = false) },
                    onRetryMessage = { prompt -> viewModel.sendMessage(prompt, isRetry = true) },
                    onStopGeneration = viewModel::stopGeneration,
                    onDismissError = viewModel::dismissGenerationError,
                    modifier = contentModifier,
                )

                AppDestination.MODULES -> ModulesScreen(
                    onOpenCoreChat = { currentDestination = AppDestination.CHAT },
                    modifier = contentModifier,
                )

                AppDestination.LIBRARY -> LibraryScreen(
                    knowledgeState = knowledgeState,
                    onSaveEntry = viewModel::saveKnowledgeEntry,
                    onDeleteEntry = viewModel::deleteKnowledgeEntry,
                    modifier = contentModifier,
                )

                AppDestination.TASKS -> TasksScreen(
                    tasksState = tasksState,
                    onSaveTask = viewModel::saveTask,
                    onToggleTask = viewModel::toggleTaskCompleted,
                    onDeleteTask = viewModel::deleteTask,
                    modifier = contentModifier,
                )

                AppDestination.SETTINGS -> SettingsScreen(
                    displayName = displayName,
                    email = email,
                    isOnline = isOnline,
                    themeMode = themeMode,
                    languageMode = defaultLanguageMode,
                    aiMetadata = viewModel.aiMetadata,
                    onThemeModeChange = viewModel::setThemeMode,
                    onLanguageModeChange = viewModel::setConversationLanguage,
                    onSignOut = {
                        viewModel.stopGeneration()
                        scope.launch {
                            signOutUser(credentialManager, scope)
                        }
                    },
                    modifier = contentModifier,
                )
            }
        }

        if (useNavRail) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            Spacer(modifier = Modifier.height(6.dp))
                            CyberAiMark(size = 36.dp)
                            Spacer(modifier = Modifier.height(8.dp))
                        },
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Box(modifier = Modifier.weight(1f)) {
                        screenContent(Modifier.fillMaxSize())
                    }
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .windowInsetsPadding(WindowInsets(0, 0, 0, 0)),
                ) {
                    screenContent(Modifier.fillMaxSize())
                }
            }
        }
    }
}
