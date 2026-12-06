package com.example.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.AppProject
import com.example.model.GeneratedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ProjectZipExporter {

    fun suggestedZipFileName(projectName: String): String {
        val slug = projectName.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "appforge_project" }
        return "${slug}_source.zip"
    }

    suspend fun writeProjectZipToUri(
        context: Context,
        destinationUri: Uri,
        project: AppProject,
        files: List<GeneratedFile>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val out = context.contentResolver.openOutputStream(destinationUri)
                ?: throw IllegalStateException("No se pudo abrir el archivo de destino.")
            out.use { stream ->
                writeZipArchive(stream, project, files)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun shareProjectZip(
        context: Context,
        project: AppProject,
        files: List<GeneratedFile>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val zipFile = File(exportDir, suggestedZipFileName(project.name))
            FileOutputStream(zipFile).use { fos ->
                writeZipArchive(fos, project, files)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                zipFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${project.name} (${project.targetFramework.badge})")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(
                shareIntent,
                context.getString(R.string.export_zip_chooser)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(chooser)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun writeZipArchive(
        outputStream: OutputStream,
        project: AppProject,
        files: List<GeneratedFile>
    ) {
        val rootSlug = project.name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "appforge_app" }

        ZipOutputStream(outputStream).use { zip ->
            val seenPaths = mutableSetOf<String>()
            files.forEach { file ->
                val cleanPath = file.filePath.trimStart('/')
                if (cleanPath.isNotEmpty() && seenPaths.add(cleanPath)) {
                    zip.putNextEntry(ZipEntry("$rootSlug/$cleanPath"))
                    zip.write(file.content.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
            val manifestNote = buildString {
                appendLine("# ${project.name} - Exportado desde AppForge")
                appendLine("Framework: ${project.targetFramework.displayName}")
                appendLine("Package ID: ${project.packageId}")
                appendLine("Estado: ${project.stage.label}")
                appendLine()
                appendLine("## Resumen de Compilación (APK / AAB / IPA)")
                appendLine(project.buildConfigSummary)
            }
            if (seenPaths.add("APPFORGE_MANIFEST.md")) {
                zip.putNextEntry(ZipEntry("$rootSlug/APPFORGE_MANIFEST.md"))
                zip.write(manifestNote.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }
}
