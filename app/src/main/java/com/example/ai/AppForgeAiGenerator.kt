package com.example.ai

import android.util.Log
import com.example.data.AppForgeRepository
import com.example.model.AppProject
import com.example.model.GeneratedFile
import com.example.model.GeneratedFileDraft
import com.example.model.GeneratedProjectBundle
import com.example.model.TargetFramework
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AppForgeAiGenerator"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AppForgeAiGenerator {

    private val projectSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Clean short app display name (max 30 chars)"),
            "packageId" to Schema.string(description = "Valid reverse-DNS package identifier like com.appforge.myapp"),
            "primaryColorHex" to Schema.string(description = "Hex color string like #FF6B35"),
            "screenNames" to Schema.array(
                items = Schema.string(),
                description = "List of 3 to 6 concise screen names in Spanish"
            ),
            "buildConfigSummary" to Schema.string(
                description = "Concise APK, AAB, and IPA build configuration summary in Spanish"
            ),
            "storeListingTitle" to Schema.string(
                description = "Google Play / App Store title (max 30 chars, no buzzwords)"
            ),
            "storeListingShortDesc" to Schema.string(
                description = "Short store promotional description in Spanish (max 80 chars)"
            ),
            "storeListingFullDesc" to Schema.string(
                description = "Full store listing description in Spanish (max 600 chars)"
            ),
            "files" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "filePath" to Schema.string(description = "Relative project file path, e.g. lib/main.dart or App.tsx"),
                        "language" to Schema.string(description = "Language tag: dart, tsx, yaml, json, gradle, plist, markdown"),
                        "content" to Schema.string(description = "Complete, clean, compilable source file content")
                    )
                ),
                description = "5 to 6 essential project files ready to compile into APK/IPA"
            )
        )
    )

    private val editSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Updated or kept short app display name (max 30 chars)"),
            "appIdea" to Schema.string(description = "Concise updated app description in Spanish reflecting the applied change (max 300 chars)"),
            "packageId" to Schema.string(description = "Valid reverse-DNS package identifier like com.appforge.myapp"),
            "primaryColorHex" to Schema.string(description = "Hex color string like #FF6B35"),
            "screenNames" to Schema.array(
                items = Schema.string(),
                description = "Updated list of 3 to 6 concise screen names in Spanish"
            ),
            "features" to Schema.array(
                items = Schema.string(),
                description = "Updated list of 2 to 6 short feature labels in Spanish"
            ),
            "buildConfigSummary" to Schema.string(
                description = "Concise APK, AAB, and IPA build configuration summary in Spanish"
            ),
            "storeListingTitle" to Schema.string(
                description = "Google Play / App Store title (max 30 chars, no buzzwords)"
            ),
            "storeListingShortDesc" to Schema.string(
                description = "Short store promotional description in Spanish (max 80 chars)"
            ),
            "storeListingFullDesc" to Schema.string(
                description = "Full store listing description in Spanish (max 600 chars)"
            ),
            "updatedFiles" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "filePath" to Schema.string(description = "Relative project file path, e.g. lib/main.dart or App.tsx"),
                        "language" to Schema.string(description = "Language tag: dart, tsx, yaml, json, gradle, plist, markdown"),
                        "content" to Schema.string(description = "Complete updated source content for this file")
                    )
                ),
                description = "Only the files that were created or modified (typically 1 to 3 files; 5 to 6 if project had no existing files)"
            ),
            "removedFilePaths" to Schema.array(
                items = Schema.string(),
                description = "Optional list of file paths to delete"
            )
        ),
        optionalProperties = listOf("removedFilePaths")
    )

    private fun buildConfig(level: ThinkingLevel, schema: Schema = projectSchema) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            "Eres AppForge, un arquitecto experto en desarrollo móvil multiplataforma (Flutter y React Native). " +
                "Tu tarea es generar proyectos móviles completos, limpios, bien estructurados y listos para compilar " +
                "en APK/AAB (Android) e IPA (iOS) y publicar en Google Play y App Store. " +
                "Incluye siempre manifiestos/configuración de plataforma (pubspec.yaml + android/app/build.gradle.kts + ios/Runner/Info.plist " +
                "para Flutter, o package.json + app.json + android/app/build.gradle + ios/Podfile para React Native), " +
                "el código principal de la app con pantallas reales funcionales usando el color primario elegido y las funcionalidades pedidas, " +
                "y una guía README_BUILD.md. Responde siempre en JSON estricto siguiendo el esquema."
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, projectSchema),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, projectSchema),
            systemInstruction = systemPrompt
        )
    }

    private val primaryEditModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, editSchema),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackEditModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, editSchema),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is ResponseStoppedException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateProject(
        appNameInput: String,
        appIdea: String,
        framework: TargetFramework,
        packageIdInput: String,
        primaryColorHex: String,
        selectedFeatures: List<String>,
        onProgress: (Int) -> Unit
    ): GeneratedProjectBundle {
        val featuresText = if (selectedFeatures.isEmpty()) {
            "Navegación moderna, Tema Material/Adaptive"
        } else {
            selectedFeatures.joinToString(", ")
        }
        val prompt = """
            Genera un proyecto completo en ${framework.displayName} para la siguiente aplicación:
            - Nombre sugerido: ${appNameInput.ifBlank { "MiApp" }}
            - Descripción de la app: $appIdea
            - Package / Bundle ID: ${AppForgeRepository.sanitizePackageId(packageIdInput)}
            - Color primario de marca: ${AppForgeRepository.sanitizeHexColor(primaryColorHex)}
            - Módulos no-code seleccionados: $featuresText

            Requisitos de archivos (genera entre 5 y 6 archivos completos):
            ${
            if (framework == TargetFramework.FLUTTER) {
                "1. pubspec.yaml (dependencias acordes)\n" +
                    "2. lib/main.dart (entrada principal con ThemeData usando el color primario y navegación entre pantallas)\n" +
                    "3. lib/screens/home_screen.dart (pantalla principal rica y funcional acorde a la idea)\n" +
                    "4. android/app/build.gradle.kts (applicationId y configuración release para APK/AAB)\n" +
                    "5. ios/Runner/Info.plist (CFBundleIdentifier y configuración básica para IPA)\n" +
                    "6. README_BUILD.md (comandos flutter build apk --release, appbundle e ipa)"
            } else {
                "1. package.json (dependencias React Native / Expo o CLI acordes)\n" +
                    "2. App.tsx (componente raíz con navegación y tema usando el color primario)\n" +
                    "3. src/screens/HomeScreen.tsx (pantalla principal funcional acorde a la idea)\n" +
                    "4. android/app/build.gradle (applicationId y buildTypes release para APK/AAB)\n" +
                    "5. ios/Podfile (configuración básica para compilación IPA)\n" +
                    "6. README_BUILD.md (comandos de compilación APK/AAB e IPA)"
            }
        }
        """.trimIndent()

        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onProgress(buffer.length)
                }
            }
            buffer.toString()
        }

        return parseProjectBundle(
            rawJson = rawJson,
            fallbackName = appNameInput,
            appIdea = appIdea,
            framework = framework,
            fallbackPackageId = packageIdInput,
            fallbackColorHex = primaryColorHex,
            selectedFeatures = selectedFeatures
        )
    }

    suspend fun editProjectWithAi(
        project: AppProject,
        existingFiles: List<GeneratedFile>,
        editInstruction: String,
        onProgress: (Int) -> Unit
    ): GeneratedProjectBundle {
        val currentFilesContext = if (existingFiles.isEmpty()) {
            "(No hay archivos previos cargados; genera 5 archivos completos del proyecto.)"
        } else {
            existingFiles.take(8).joinToString("\n\n") { file ->
                val maxLen = if (file.language in setOf("dart", "tsx", "ts", "js")) 1800 else 600
                val snippet = file.content.take(maxLen)
                "--- ARCHIVO: ${file.filePath} (${file.language}) ---\n$snippet"
            }
        }
        val prompt = """
            Edita este proyecto existente en ${project.targetFramework.displayName} aplicando exactamente la instrucción del usuario.
            ${
            if (existingFiles.isNotEmpty()) {
                "IMPORTANTE PARA VELOCIDAD: En `updatedFiles`, devuelve ÚNICAMENTE los archivos que deban modificarse o crearse nuevos (por ejemplo 1 a 3 archivos de código/configuración); todos los demás archivos existentes se conservarán automáticamente intactos."
            } else {
                "Genera los 5 archivos principales completos en `updatedFiles`."
            }
        }

            Contexto actual del proyecto:
            - Nombre: ${project.name}
            - Idea actual: ${project.appIdea}
            - Package ID: ${project.packageId}
            - Color primario actual: ${project.primaryColorHex}
            - Pantallas actuales: ${project.screenNames.joinToString(", ")}
            - Módulos actuales: ${project.features.joinToString(", ")}

            Archivos actuales del proyecto:
            $currentFilesContext

            INSTRUCCIÓN DE EDICIÓN DEL USUARIO:
            $editInstruction

            Actualiza `appIdea`, `primaryColorHex`, `screenNames`, `features`, las descripciones de tienda y `updatedFiles` de acuerdo con el cambio pedido. Responde únicamente en JSON estricto.
        """.trimIndent()

        val rawJson = runWithFallback(
            primary = primaryEditModel,
            fallback = fallbackEditModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onProgress(buffer.length)
                }
            }
            buffer.toString()
        }

        return parseEditBundle(
            rawJson = rawJson,
            project = project,
            existingFiles = existingFiles
        )
    }

    private fun parseEditBundle(
        rawJson: String,
        project: AppProject,
        existingFiles: List<GeneratedFile>
    ): GeneratedProjectBundle {
        if (rawJson.isBlank()) {
            throw IllegalStateException("El modelo devolvió una respuesta vacía.")
        }

        val json = JSONObject(rawJson)
        val name = json.optString("name", project.name).ifBlank { project.name }.take(60)
        val updatedIdea = json.optString("appIdea", project.appIdea).ifBlank { project.appIdea }.take(600)
        val packageId = AppForgeRepository.sanitizePackageId(
            json.optString("packageId", project.packageId).ifBlank { project.packageId }
        )
        val colorHex = AppForgeRepository.sanitizeHexColor(
            json.optString("primaryColorHex", project.primaryColorHex).ifBlank { project.primaryColorHex }
        )

        val screensArray = json.optJSONArray("screenNames")
        val screenNames = buildList {
            if (screensArray != null) {
                for (i in 0 until screensArray.length()) {
                    val s = screensArray.optString(i).trim()
                    if (s.isNotEmpty()) add(s.take(40))
                }
            }
        }.ifEmpty { project.screenNames.ifEmpty { listOf("Inicio", "Explorar", "Perfil") } }.take(12)

        val featuresArray = json.optJSONArray("features")
        val features = buildList {
            if (featuresArray != null) {
                for (i in 0 until featuresArray.length()) {
                    val f = featuresArray.optString(i).trim()
                    if (f.isNotEmpty()) add(f.take(40))
                }
            }
        }.ifEmpty { project.features }.take(12)

        val buildSummary = json.optString("buildConfigSummary", project.buildConfigSummary).take(1500)
        val storeTitle = json.optString("storeListingTitle", project.storeListingTitle.ifBlank { name }).take(60)
        val storeShort = json.optString("storeListingShortDesc", project.storeListingShortDesc.ifBlank { updatedIdea.take(80) }).take(120)
        val storeFull = json.optString("storeListingFullDesc", project.storeListingFullDesc.ifBlank { updatedIdea }).take(2500)

        val removedPaths = buildSet {
            val removedArray = json.optJSONArray("removedFilePaths")
            if (removedArray != null) {
                for (i in 0 until removedArray.length()) {
                    val path = removedArray.optString(i).trim()
                    if (path.isNotEmpty()) add(path)
                }
            }
        }

        val updatedFilesArray = json.optJSONArray("updatedFiles") ?: json.optJSONArray("files")
        val updatedByPath = linkedMapOf<String, GeneratedFileDraft>()
        if (updatedFilesArray != null) {
            for (i in 0 until updatedFilesArray.length()) {
                val fileObj = updatedFilesArray.optJSONObject(i) ?: continue
                val filePath = fileObj.optString("filePath").trim().take(160)
                val language = fileObj.optString("language", "txt").trim().take(24)
                val fileContent = fileObj.optString("content").take(65000)
                if (filePath.isNotEmpty() && fileContent.isNotEmpty()) {
                    updatedByPath[filePath] = GeneratedFileDraft(
                        filePath = filePath,
                        language = language.ifEmpty { "txt" },
                        content = fileContent
                    )
                }
            }
        }

        val mergedMap = linkedMapOf<String, GeneratedFileDraft>()
        existingFiles.forEach { old ->
            val path = old.filePath.trim()
            if (path.isNotEmpty() && path !in removedPaths) {
                mergedMap[path] = GeneratedFileDraft(
                    filePath = path,
                    language = old.language.ifBlank { "txt" },
                    content = old.content
                )
            }
        }
        updatedByPath.forEach { (path, draft) ->
            mergedMap[path] = draft
        }

        val finalFiles = mergedMap.values.toList()
        if (finalFiles.isEmpty()) {
            throw IllegalStateException("No se pudieron actualizar los archivos del proyecto.")
        }

        return GeneratedProjectBundle(
            name = name,
            appIdea = updatedIdea,
            framework = project.targetFramework,
            packageId = packageId,
            primaryColorHex = colorHex,
            screenNames = screenNames,
            features = features,
            buildConfigSummary = buildSummary,
            storeListingTitle = storeTitle,
            storeListingShortDesc = storeShort,
            storeListingFullDesc = storeFull,
            files = finalFiles
        )
    }

    private fun parseProjectBundle(
        rawJson: String,
        fallbackName: String,
        appIdea: String,
        framework: TargetFramework,
        fallbackPackageId: String,
        fallbackColorHex: String,
        selectedFeatures: List<String>
    ): GeneratedProjectBundle {
        if (rawJson.isBlank()) {
            throw IllegalStateException("El modelo devolvió una respuesta vacía.")
        }

        val json = JSONObject(rawJson)
        val name = json.optString("name", fallbackName).ifBlank { fallbackName.ifBlank { "MiApp" } }.take(60)
        val packageId = AppForgeRepository.sanitizePackageId(
            json.optString("packageId", fallbackPackageId).ifBlank { fallbackPackageId }
        )
        val colorHex = AppForgeRepository.sanitizeHexColor(
            json.optString("primaryColorHex", fallbackColorHex).ifBlank { fallbackColorHex }
        )

        val screensArray = json.optJSONArray("screenNames")
        val screenNames = buildList {
            if (screensArray != null) {
                for (i in 0 until screensArray.length()) {
                    val s = screensArray.optString(i).trim()
                    if (s.isNotEmpty()) add(s.take(40))
                }
            }
        }.ifEmpty { listOf("Inicio", "Explorar", "Perfil") }.take(12)

        val buildSummary = json.optString("buildConfigSummary", "").take(1500)
        val storeTitle = json.optString("storeListingTitle", name).take(60)
        val storeShort = json.optString("storeListingShortDesc", appIdea.take(80)).take(120)
        val storeFull = json.optString("storeListingFullDesc", appIdea).take(2500)

        val filesArray = json.optJSONArray("files")
        val files = buildList {
            if (filesArray != null) {
                for (i in 0 until filesArray.length()) {
                    val fileObj = filesArray.optJSONObject(i) ?: continue
                    val filePath = fileObj.optString("filePath").trim().take(160)
                    val language = fileObj.optString("language", "txt").trim().take(24)
                    val fileContent = fileObj.optString("content").take(65000)
                    if (filePath.isNotEmpty() && fileContent.isNotEmpty()) {
                        add(
                            GeneratedFileDraft(
                                filePath = filePath,
                                language = language.ifEmpty { "txt" },
                                content = fileContent
                            )
                        )
                    }
                }
            }
        }

        if (files.isEmpty()) {
            throw IllegalStateException("No se pudieron generar los archivos del proyecto.")
        }

        return GeneratedProjectBundle(
            name = name,
            appIdea = appIdea.trim().take(600),
            framework = framework,
            packageId = packageId,
            primaryColorHex = colorHex,
            screenNames = screenNames,
            features = selectedFeatures.take(12),
            buildConfigSummary = buildSummary,
            storeListingTitle = storeTitle,
            storeListingShortDesc = storeShort,
            storeListingFullDesc = storeFull,
            files = files
        )
    }
}
