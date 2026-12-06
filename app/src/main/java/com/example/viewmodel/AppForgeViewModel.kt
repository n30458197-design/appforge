package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AppForgeAiGenerator
import com.example.data.AppForgeRepository
import com.example.model.AppProject
import com.example.model.GeneratedFile
import com.example.model.GenerationState
import com.example.model.TargetFramework
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppForgeViewModel(
    private val repository: AppForgeRepository,
    private val aiGenerator: AppForgeAiGenerator,
    private val currentUserId: String
) : ViewModel() {

    val projectsState: StateFlow<UiState<List<AppProject>>> = repository.observeProjects(currentUserId)
        .map<List<AppProject>, UiState<List<AppProject>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing projects", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "No se pudieron cargar los proyectos."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedProjectFilesState: StateFlow<UiState<List<GeneratedFile>>> = _selectedProjectId
        .flatMapLatest { projectId ->
            if (projectId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeProjectFiles(currentUserId, projectId)
                    .map<List<GeneratedFile>, UiState<List<GeneratedFile>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing project files", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "No se pudieron cargar los archivos."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _aiEditState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val aiEditState: StateFlow<GenerationState> = _aiEditState.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun selectProject(projectId: String?) {
        _selectedProjectId.value = projectId
    }

    fun clearGenerationState() {
        _generationState.value = GenerationState.Idle
    }

    fun clearAiEditState() {
        _aiEditState.value = GenerationState.Idle
    }

    fun consumeActionMessage() {
        _actionMessage.value = null
    }

    fun showMessage(message: String) {
        _actionMessage.value = message
    }

    fun forgeProject(
        appName: String,
        appIdea: String,
        framework: TargetFramework,
        packageId: String,
        primaryColorHex: String,
        selectedFeatures: List<String>,
        existingProjectId: String? = null
    ) {
        if (appIdea.isBlank()) {
            _generationState.value = GenerationState.Error("Describe brevemente tu aplicación antes de generarla.")
            return
        }
        viewModelScope.launch {
            _generationState.value = GenerationState.Streaming(
                statusMessage = "Diseñando arquitectura ${framework.badge} con IA...",
                charsReceived = 0
            )
            try {
                val bundle = aiGenerator.generateProject(
                    appNameInput = appName,
                    appIdea = appIdea,
                    framework = framework,
                    packageIdInput = packageId,
                    primaryColorHex = primaryColorHex,
                    selectedFeatures = selectedFeatures,
                    onProgress = { chars ->
                        _generationState.value = GenerationState.Streaming(
                            statusMessage = "Generando código fuente y configuración APK/IPA...",
                            charsReceived = chars
                        )
                    }
                )
                _generationState.value = GenerationState.Streaming(
                    statusMessage = "Guardando proyecto en la nube...",
                    charsReceived = bundle.files.sumOf { it.content.length }
                )
                val saveResult = repository.saveGeneratedProject(bundle, existingProjectId)
                saveResult.fold(
                    onSuccess = { savedId ->
                        _selectedProjectId.value = savedId
                        _generationState.value = GenerationState.Success(savedId)
                        _actionMessage.value = "¡Proyecto ${bundle.name} forjado correctamente!"
                    },
                    onFailure = { err ->
                        _generationState.value = GenerationState.Error(
                            err.localizedMessage ?: "No se pudo guardar el proyecto en Firestore."
                        )
                    }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Project generation timed out", e)
                _generationState.value = GenerationState.Error(
                    "La generación tardó demasiado. Inténtalo de nuevo con una descripción más concisa."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Project generation failed", e)
                _generationState.value = GenerationState.Error(
                    e.localizedMessage ?: "Error al generar el proyecto con Firebase AI."
                )
            }
        }
    }

    fun editProjectWithAi(
        project: AppProject,
        currentFiles: List<GeneratedFile>,
        editInstruction: String
    ) {
        if (editInstruction.isBlank()) {
            _aiEditState.value = GenerationState.Error("Escribe qué cambio quieres que realice la IA.")
            return
        }
        viewModelScope.launch {
            _aiEditState.value = GenerationState.Streaming(
                statusMessage = "Analizando ${project.name} y aplicando cambios...",
                charsReceived = 0
            )
            try {
                val resolvedFiles = if (currentFiles.isNotEmpty()) {
                    currentFiles
                } else {
                    repository.getProjectFilesOnce(currentUserId, project.id)
                }
                val updatedBundle = aiGenerator.editProjectWithAi(
                    project = project,
                    existingFiles = resolvedFiles,
                    editInstruction = editInstruction.trim(),
                    onProgress = { chars ->
                        _aiEditState.value = GenerationState.Streaming(
                            statusMessage = "Actualizando código y diseño con IA...",
                            charsReceived = chars
                        )
                    }
                )
                _aiEditState.value = GenerationState.Streaming(
                    statusMessage = "Guardando cambios en la nube...",
                    charsReceived = updatedBundle.files.sumOf { it.content.length }
                )
                val saveResult = repository.saveGeneratedProject(updatedBundle, existingProjectId = project.id)
                saveResult.fold(
                    onSuccess = { savedId ->
                        _aiEditState.value = GenerationState.Success(savedId)
                        _actionMessage.value = "Proyecto actualizado con IA."
                    },
                    onFailure = { err ->
                        _aiEditState.value = GenerationState.Error(
                            err.localizedMessage ?: "No se pudieron guardar los cambios en Firestore."
                        )
                    }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI edit timed out", e)
                _aiEditState.value = GenerationState.Error(
                    "La edición tardó demasiado. Inténtalo de nuevo con un cambio más específico."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI edit failed", e)
                _aiEditState.value = GenerationState.Error(
                    e.localizedMessage ?: "Error al editar el proyecto con Firebase AI."
                )
            }
        }
    }

    fun saveStoreListingAndChecklist(
        projectId: String,
        title: String,
        shortDesc: String,
        fullDesc: String,
        privacyPolicyReady: Boolean,
        iconsReady: Boolean,
        signingKeyReady: Boolean,
        releaseTested: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.updateStoreListingAndChecklist(
                projectId = projectId,
                storeListingTitle = title,
                storeListingShortDesc = shortDesc,
                storeListingFullDesc = fullDesc,
                privacyPolicyReady = privacyPolicyReady,
                iconsReady = iconsReady,
                signingKeyReady = signingKeyReady,
                releaseTested = releaseTested
            )
            result.fold(
                onSuccess = {
                    _actionMessage.value = "Checklist y ficha de tienda guardados."
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Error al guardar cambios."
                }
            )
        }
    }

    fun deleteProject(projectId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.deleteProject(projectId)
            result.fold(
                onSuccess = {
                    if (_selectedProjectId.value == projectId) {
                        _selectedProjectId.value = null
                    }
                    _actionMessage.value = "Proyecto eliminado."
                    onDeleted()
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "No se pudo eliminar el proyecto."
                }
            )
        }
    }

    private companion object {
        const val TAG = "AppForgeVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
