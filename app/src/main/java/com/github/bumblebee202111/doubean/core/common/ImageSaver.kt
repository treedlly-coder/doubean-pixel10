package com.github.bumblebee202111.doubean.core.common

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.net.toUri
import coil3.ImageLoader
import com.github.bumblebee202111.doubean.coroutines.AppDispatchers
import com.github.bumblebee202111.doubean.coroutines.Dispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

class ImageSaver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val imageLoader: ImageLoader,
    @Dispatcher(AppDispatchers.IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun saveImage(imageUrl: String): Result<String> = withContext(ioDispatcher) {
        val snapshot = imageLoader.diskCache?.openSnapshot(imageUrl)
            ?: return@withContext Result.failure(NoSuchElementException())

        snapshot.use {
            val cachedFile = it.data.toFile()
            val filename =
                imageUrl.toUri().lastPathSegment ?: "douban_image_${System.currentTimeMillis()}.jpg"
            val resolver = context.contentResolver
            var insertedUri: Uri? = null

            try {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/*")
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/Douban"
                    )
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val uri = resolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    contentValues
                ) ?: throw IOException("Failed to create MediaStore record.")
                insertedUri = uri

                resolver.openOutputStream(uri)?.use { outputStream ->
                    cachedFile.inputStream().use { inputStream ->
                        inputStream.copyTo(outputStream)
                    }
                } ?: throw IOException("Failed to open output stream.")

                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                val updatedRows = resolver.update(uri, publishValues, null, null)
                if (updatedRows != 1) {
                    throw IOException("Failed to publish MediaStore record (updated=$updatedRows).")
                }

                Result.success("Pictures/Douban/$filename")
            } catch (e: Exception) {
                insertedUri?.let { uri ->
                    runCatching { resolver.delete(uri, null, null) }
                }
                if (e is CancellationException) throw e
                Result.failure(e)
            }
        }
    }
}