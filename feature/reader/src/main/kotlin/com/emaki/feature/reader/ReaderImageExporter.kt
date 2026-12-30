package com.emaki.feature.reader

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Platform image export boundary for the reader: MediaStore gallery insert on API 29+ (scoped
 * storage), SAF document write for destinations picked on API 26–28, and FileProvider sharing.
 */
interface ReaderImageExporter {
    /** API 26–28 have no scoped MediaStore writes, so saving asks for a SAF destination instead. */
    fun requiresDestinationPicker(): Boolean = false

    suspend fun saveToGallery(bytes: ByteArray, fileName: String, mimeType: String): AppResult<Unit>

    suspend fun saveToDocument(uri: Uri, bytes: ByteArray, mimeType: String): AppResult<Unit>

    suspend fun share(bytes: ByteArray, fileName: String, mimeType: String): AppResult<Unit>
}

class AndroidReaderImageExporter(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val shareUriFactory: (File) -> Uri = { file ->
        FileProvider.getUriForFile(
            context.applicationContext,
            "${context.applicationContext.packageName}.$FILE_PROVIDER_SUFFIX",
            file,
        )
    },
) : ReaderImageExporter {
    private val appContext = context.applicationContext

    override fun requiresDestinationPicker(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    override suspend fun saveToGallery(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
    ): AppResult<Unit> = withContext(ioDispatcher) {
        val resolver = appContext.contentResolver
        val pending = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                if (pending) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$GALLERY_ALBUM")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val collection = if (pending) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val uri = resolver.insert(collection, values)
                ?: return@withContext AppResult.Failure(AppError.Storage("media_store_insert_failed"))
            try {
                val stream = resolver.openOutputStream(uri)
                    ?: throw IOException("open_output_stream_failed")
                stream.use { output ->
                    output.write(bytes)
                    output.flush()
                }
                if (pending) {
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                }
                AppResult.Success(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                AppResult.Failure(AppError.Storage(error.message ?: "save_failed"))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppResult.Failure(AppError.Storage(error.message ?: "save_failed"))
        }
    }

    override suspend fun saveToDocument(
        uri: Uri,
        bytes: ByteArray,
        mimeType: String,
    ): AppResult<Unit> = withContext(ioDispatcher) {
        try {
            val stream = appContext.contentResolver.openOutputStream(uri, "wt")
                ?: return@withContext AppResult.Failure(AppError.Storage("open_output_stream_failed"))
            stream.use { output ->
                output.write(bytes)
                output.flush()
            }
            AppResult.Success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppResult.Failure(AppError.Storage(error.message ?: "save_failed"))
        }
    }

    override suspend fun share(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
    ): AppResult<Unit> = withContext(ioDispatcher) {
        try {
            val directory = File(appContext.cacheDir, SHARE_DIR)
            if (!directory.exists() && !directory.mkdirs()) {
                throw IOException("share_dir_failed")
            }
            val safeName = File(fileName).name.ifBlank { "emaki_image.jpg" }
            val file = File(directory, safeName)
            file.writeBytes(bytes)
            val uri = shareUriFactory(file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, null).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            appContext.startActivity(chooser)
            AppResult.Success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: ActivityNotFoundException) {
            AppResult.Failure(AppError.Storage(error.message ?: "share_unavailable"))
        } catch (error: Exception) {
            AppResult.Failure(AppError.Storage(error.message ?: "share_failed"))
        }
    }

    private companion object {
        const val GALLERY_ALBUM = "Emaki"
        const val SHARE_DIR = "reader_share"
        const val FILE_PROVIDER_SUFFIX = "reader.fileprovider"
    }
}
