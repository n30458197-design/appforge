package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.AppProject
import com.example.model.GeneratedFile
import com.example.model.GeneratedProjectBundle
import com.example.model.ReleaseStage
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

class AppForgeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para guardar o consultar proyectos.")

    fun observeProjects(userId: String): Flow<List<AppProject>> = flow {
        require(userId.isNotBlank()) { "El identificador de usuario no puede estar vacío." }
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AppProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProjectFiles(userId: String, projectId: String): Flow<List<GeneratedFile>> = flow {
        require(userId.isNotBlank() && projectId.isNotBlank()) { "Usuario o proyecto inválido." }
        val path = "users/$userId/projects/$projectId/files"
        emitAll(
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("files")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GeneratedFile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.filePath }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getProjectFilesOnce(userId: String, projectId: String): List<GeneratedFile> {
        if (userId.isBlank() || projectId.isBlank()) return emptyList()
        return try {
            val snapshot = db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("files")
                .get()
                .await()
            snapshot.toObjects(
                GeneratedFile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedBy { it.filePath }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveGeneratedProject(
        bundle: GeneratedProjectBundle,
        existingProjectId: String? = null
    ): Result<String> {
        val currentUid = auth.currentUser?.uid
        var targetPath = "users/${currentUid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val sanitizedName = bundle.name.trim().take(60).ifEmpty { "MiApp" }
            val sanitizedIdea = bundle.appIdea.trim().take(600).ifEmpty { "Aplicación móvil" }
            val sanitizedPackage = sanitizePackageId(bundle.packageId)
            val sanitizedColor = sanitizeHexColor(bundle.primaryColorHex)
            val sanitizedScreens = bundle.screenNames.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(12)
            val sanitizedFeatures = bundle.features.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(12)
            val sanitizedBuildSummary = bundle.buildConfigSummary.trim().take(1500)
            val sanitizedStoreTitle = bundle.storeListingTitle.trim().take(60)
            val sanitizedShortDesc = bundle.storeListingShortDesc.trim().take(120)
            val sanitizedFullDesc = bundle.storeListingFullDesc.trim().take(2500)

            val projectsCol = db.collection("users").document(uid).collection("projects")
            val isNew = existingProjectId.isNullOrBlank()
            val projectRef = if (isNew) {
                projectsCol.document()
            } else {
                projectsCol.document(existingProjectId)
            }
            val projectId = projectRef.id
            targetPath = projectRef.path

            val existingFiles = if (!isNew) {
                projectRef.collection("files").get().await().documents
            } else {
                emptyList()
            }

            val batch = db.batch()

            if (isNew) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "name" to sanitizedName,
                    "appIdea" to sanitizedIdea,
                    "framework" to bundle.framework.name,
                    "packageId" to sanitizedPackage,
                    "primaryColorHex" to sanitizedColor,
                    "releaseStage" to ReleaseStage.GENERATED.name,
                    "screenNames" to sanitizedScreens,
                    "features" to sanitizedFeatures,
                    "buildConfigSummary" to sanitizedBuildSummary,
                    "storeListingTitle" to sanitizedStoreTitle,
                    "storeListingShortDesc" to sanitizedShortDesc,
                    "storeListingFullDesc" to sanitizedFullDesc,
                    "privacyPolicyReady" to false,
                    "iconsReady" to false,
                    "signingKeyReady" to false,
                    "releaseTested" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(projectRef, createPayload)
            } else {
                val updatePayload = mapOf(
                    "name" to sanitizedName,
                    "appIdea" to sanitizedIdea,
                    "framework" to bundle.framework.name,
                    "packageId" to sanitizedPackage,
                    "primaryColorHex" to sanitizedColor,
                    "releaseStage" to ReleaseStage.GENERATED.name,
                    "screenNames" to sanitizedScreens,
                    "features" to sanitizedFeatures,
                    "buildConfigSummary" to sanitizedBuildSummary,
                    "storeListingTitle" to sanitizedStoreTitle,
                    "storeListingShortDesc" to sanitizedShortDesc,
                    "storeListingFullDesc" to sanitizedFullDesc,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.update(projectRef, updatePayload)
                existingFiles.forEach { oldDoc ->
                    batch.delete(oldDoc.reference)
                }
            }

            val filesCol = projectRef.collection("files")
            bundle.files.take(15).forEach { fileDraft ->
                val fileRef = filesCol.document()
                val filePayload = mapOf(
                    "projectId" to projectId,
                    "filePath" to fileDraft.filePath.trim().take(160).ifEmpty { "README.md" },
                    "language" to fileDraft.language.trim().take(24).ifEmpty { "txt" },
                    "content" to fileDraft.content.take(65000).ifEmpty { "// Empty file" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(fileRef, filePayload)
            }

            batch.commit().await()
            Result.success(projectId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingProjectId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                targetPath
            )
            Result.failure(e)
        }
    }

    suspend fun updateStoreListingAndChecklist(
        projectId: String,
        storeListingTitle: String,
        storeListingShortDesc: String,
        storeListingFullDesc: String,
        privacyPolicyReady: Boolean,
        iconsReady: Boolean,
        signingKeyReady: Boolean,
        releaseTested: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "El ID del proyecto no puede estar vacío." }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path

            val allReady = privacyPolicyReady && iconsReady && signingKeyReady && releaseTested
            val nextStage = if (allReady) ReleaseStage.READY_FOR_STORE.name else ReleaseStage.GENERATED.name

            docRef.update(
                mapOf(
                    "releaseStage" to nextStage,
                    "storeListingTitle" to storeListingTitle.trim().take(60),
                    "storeListingShortDesc" to storeListingShortDesc.trim().take(120),
                    "storeListingFullDesc" to storeListingFullDesc.trim().take(2500),
                    "privacyPolicyReady" to privacyPolicyReady,
                    "iconsReady" to iconsReady,
                    "signingKeyReady" to signingKeyReady,
                    "releaseTested" to releaseTested,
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

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "El ID del proyecto no puede estar vacío." }
            val projectRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = projectRef.path
            val filesSnapshot = projectRef.collection("files").get().await()
            val batch = db.batch()
            filesSnapshot.documents.forEach { fileDoc ->
                batch.delete(fileDoc.reference)
            }
            batch.delete(projectRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
        private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6,8}$")

        fun sanitizePackageId(raw: String): String {
            val cleaned = raw.trim().lowercase()
                .replace(Regex("[^a-z0-9._]"), "")
                .trim('.')
            return if (cleaned.length in 3..100 && PACKAGE_REGEX.matches(cleaned)) {
                cleaned
            } else {
                "com.appforge.generated"
            }
        }

        fun sanitizeHexColor(raw: String): String {
            val trimmed = raw.trim()
            val withHash = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
            return if (HEX_COLOR_REGEX.matches(withHash)) withHash else "#FF6B35"
        }
    }
}
