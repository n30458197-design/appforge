package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AppForgeAiGenerator
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.AppForgeRepository
import com.example.firebase.configureAppCheck
import com.example.model.AppProject
import com.example.model.UiState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.NoCodeBuilderScreen
import com.example.ui.screens.ProjectDetailScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.AppForgeTheme
import com.example.viewmodel.AppForgeViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            AppForgeTheme {
                AppNavigation()
            }
        }
    }
}

private sealed interface StudioScreen {
    data object Home : StudioScreen
    data class Builder(
        val editingProject: AppProject? = null
    ) : StudioScreen
    data class Detail(val projectId: String) : StudioScreen
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { })
    } else {
        key(user.uid) {
            AuthenticatedAppForge(
                currentUserId = user.uid,
                userEmail = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedAppForge(
    currentUserId: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AppForgeViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AppForgeViewModel(
                    repository = AppForgeRepository(db),
                    aiGenerator = AppForgeAiGenerator(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val filesState by viewModel.selectedProjectFilesState.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val aiEditState by viewModel.aiEditState.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    var currentScreen by remember(currentUserId) { mutableStateOf<StudioScreen>(StudioScreen.Home) }

    when (val screen = currentScreen) {
        is StudioScreen.Home -> {
            StudioHomeScreen(
                userEmail = userEmail,
                projectsState = projectsState,
                actionMessage = actionMessage,
                onConsumeMessage = viewModel::consumeActionMessage,
                onCreateNewProject = {
                    viewModel.clearGenerationState()
                    currentScreen = StudioScreen.Builder(editingProject = null)
                },
                onOpenProject = { project ->
                    viewModel.selectProject(project.id)
                    currentScreen = StudioScreen.Detail(project.id)
                },
                onDeleteProject = { projectId ->
                    viewModel.deleteProject(projectId)
                },
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }

        is StudioScreen.Builder -> {
            NoCodeBuilderScreen(
                editingProject = screen.editingProject,
                generationState = generationState,
                onForgeClick = { appName, appIdea, framework, packageId, colorHex, features ->
                    viewModel.forgeProject(
                        appName = appName,
                        appIdea = appIdea,
                        framework = framework,
                        packageId = packageId,
                        primaryColorHex = colorHex,
                        selectedFeatures = features,
                        existingProjectId = screen.editingProject?.id
                    )
                },
                onClearGenerationState = viewModel::clearGenerationState,
                onProjectGenerated = { newProjectId ->
                    viewModel.selectProject(newProjectId)
                    currentScreen = StudioScreen.Detail(newProjectId)
                },
                onBack = {
                    val editing = screen.editingProject
                    currentScreen = if (editing != null) {
                        StudioScreen.Detail(editing.id)
                    } else {
                        StudioScreen.Home
                    }
                }
            )
        }

        is StudioScreen.Detail -> {
            val projects = (projectsState as? UiState.Success)?.data.orEmpty()
            val project = projects.firstOrNull { it.id == screen.projectId }
            if (project == null) {
                if (projectsState is UiState.Loading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    currentScreen = StudioScreen.Home
                }
            } else {
                ProjectDetailScreen(
                    project = project,
                    filesState = filesState,
                    aiEditState = aiEditState,
                    actionMessage = actionMessage,
                    onConsumeMessage = viewModel::consumeActionMessage,
                    onShowMessage = viewModel::showMessage,
                    onEditWithAi = { instruction ->
                        val currentFiles = (filesState as? UiState.Success)?.data.orEmpty()
                        viewModel.editProjectWithAi(
                            project = project,
                            currentFiles = currentFiles,
                            editInstruction = instruction
                        )
                    },
                    onClearAiEditState = viewModel::clearAiEditState,
                    onRegenerateClick = {
                        viewModel.clearGenerationState()
                        currentScreen = StudioScreen.Builder(editingProject = project)
                    },
                    onSaveStoreData = { title, shortDesc, fullDesc, privacy, icons, signing, tested ->
                        viewModel.saveStoreListingAndChecklist(
                            projectId = project.id,
                            title = title,
                            shortDesc = shortDesc,
                            fullDesc = fullDesc,
                            privacyPolicyReady = privacy,
                            iconsReady = icons,
                            signingKeyReady = signing,
                            releaseTested = tested
                        )
                    },
                    onBack = {
                        viewModel.selectProject(null)
                        currentScreen = StudioScreen.Home
                    }
                )
            }
        }
    }
}
