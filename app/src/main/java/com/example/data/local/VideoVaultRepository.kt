package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class VideoVaultRepository(
    private val context: Context,
    private val dao: VideoProjectDao
) {
    val allProjects: Flow<List<VideoProjectEntity>> = dao.observeAllProjects()

    suspend fun saveRenderedProject(project: VideoProjectEntity): Long {
        return dao.insertProject(project)
    }

    suspend fun getProject(id: Long): VideoProjectEntity? {
        return dao.getProjectById(id)
    }

    suspend fun deleteProject(project: VideoProjectEntity) = withContext(Dispatchers.IO) {
        dao.deleteProjectById(project.id)
        runCatching { File(project.videoFilePath).delete() }
        runCatching { File(project.thumbnailFilePath).delete() }
        Unit
    }

    fun getShareableVideoUri(videoFilePath: String): Uri? {
        val file = File(videoFilePath)
        if (!file.exists()) return null
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun exportToDeviceGallery(project: VideoProjectEntity): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(project.videoFilePath)
            require(sourceFile.exists()) { "Rendered video file was not found." }

            val safeName = project.title
                .replace(Regex("[^A-Za-z0-9_ -]"), "")
                .trim()
                .replace(Regex("\\s+"), "_")
                .ifEmpty { "CineForge_Video" }
            val displayName = "${safeName}_${System.currentTimeMillis()}.mp4"

            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CineForge")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create MediaStore gallery entry.")

                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: error("Unable to open gallery output stream.")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                val targetDir = File(moviesDir, "CineForge").apply { mkdirs() }
                val destFile = File(targetDir, displayName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(destFile).use { out ->
                        input.copyTo(out)
                    }
                }
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DATA, destFile.absolutePath)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                }
                resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: Uri.fromFile(destFile)
            }
        }
    }
}
