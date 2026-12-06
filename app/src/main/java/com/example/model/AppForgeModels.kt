package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TargetFramework(val displayName: String, val badge: String) {
    FLUTTER("Flutter (Dart)", "Flutter"),
    REACT_NATIVE("React Native (TSX)", "React Native");

    companion object {
        fun fromRaw(raw: String): TargetFramework =
            entries.firstOrNull { it.name == raw } ?: FLUTTER
    }
}

enum class ReleaseStage(val label: String) {
    DRAFT("Borrador"),
    GENERATED("Proyecto Generado"),
    READY_FOR_STORE("Listo para Tienda");

    companion object {
        fun fromRaw(raw: String): ReleaseStage =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

@Keep
@IgnoreExtraProperties
data class AppProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val appIdea: String = "",
    val framework: String = TargetFramework.FLUTTER.name,
    val packageId: String = "com.appforge.myapp",
    val primaryColorHex: String = "#FF6B35",
    val releaseStage: String = ReleaseStage.GENERATED.name,
    val screenNames: List<String> = emptyList(),
    val features: List<String> = emptyList(),
    val buildConfigSummary: String = "",
    val storeListingTitle: String = "",
    val storeListingShortDesc: String = "",
    val storeListingFullDesc: String = "",
    val privacyPolicyReady: Boolean = false,
    val iconsReady: Boolean = false,
    val signingKeyReady: Boolean = false,
    val releaseTested: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val targetFramework: TargetFramework
        get() = TargetFramework.fromRaw(framework)

    val stage: ReleaseStage
        get() = ReleaseStage.fromRaw(releaseStage)

    val checklistProgress: Float
        get() {
            val total = 4f
            var completed = 0
            if (privacyPolicyReady) completed++
            if (iconsReady) completed++
            if (signingKeyReady) completed++
            if (releaseTested) completed++
            return completed / total
        }
}

@Keep
@IgnoreExtraProperties
data class GeneratedFile(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val filePath: String = "",
    val language: String = "dart",
    val content: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class GeneratedFileDraft(
    val filePath: String,
    val language: String,
    val content: String
)

data class GeneratedProjectBundle(
    val name: String,
    val appIdea: String,
    val framework: TargetFramework,
    val packageId: String,
    val primaryColorHex: String,
    val screenNames: List<String>,
    val features: List<String>,
    val buildConfigSummary: String,
    val storeListingTitle: String,
    val storeListingShortDesc: String,
    val storeListingFullDesc: String,
    val files: List<GeneratedFileDraft>
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface GenerationState {
    data object Idle : GenerationState
    data class Streaming(val statusMessage: String, val charsReceived: Int) : GenerationState
    data class Success(val projectId: String) : GenerationState
    data class Error(val message: String) : GenerationState
}
