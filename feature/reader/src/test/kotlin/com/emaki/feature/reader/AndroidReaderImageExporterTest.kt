package com.emaki.feature.reader

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
class AndroidReaderImageExporterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)

    private fun exporter(
        shareUriFactory: ((File) -> Uri)? = null,
    ): AndroidReaderImageExporter = if (shareUriFactory == null) {
        AndroidReaderImageExporter(context, Dispatchers.Unconfined)
    } else {
        AndroidReaderImageExporter(context, Dispatchers.Unconfined, shareUriFactory)
    }

    private class FakeMediaProvider : ContentProvider() {
        lateinit var root: File
        val inserts = mutableListOf<ContentValues>()
        val updates = mutableListOf<ContentValues>()
        val deleted = mutableListOf<Uri>()
        var failInsert: Boolean = false
        private var nextId = 0

        override fun onCreate(): Boolean {
            root = File(context!!.cacheDir, "media")
            return true
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? {
            if (failInsert) return null
            nextId += 1
            val itemUri = Uri.withAppendedPath(uri, nextId.toString())
            fileFor(nextId).apply { parentFile?.mkdirs(); writeBytes(ByteArray(0)) }
            values?.let { inserts += ContentValues(it) }
            return itemUri
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            deleted += uri
            uri.lastPathSegment?.toIntOrNull()?.let { fileFor(it).delete() }
            return 1
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int {
            values?.let { updates += ContentValues(it) }
            return 1
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val id = uri.lastPathSegment!!.toInt()
            val file = fileFor(id).apply { parentFile?.mkdirs(); if (!exists()) writeBytes(ByteArray(0)) }
            val flags = if (mode.contains('w')) {
                ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
            } else {
                ParcelFileDescriptor.MODE_READ_ONLY
            }
            return ParcelFileDescriptor.open(file, flags)
        }

        fun bytesFor(uri: Uri): ByteArray = fileFor(uri.lastPathSegment!!.toInt()).readBytes()

        private fun fileFor(id: Int): File = File(root, "$id.bin")
    }

    @Test
    @Config(sdk = [36])
    fun saveToGalleryWritesPendingMediaStoreEntryOnApi29Plus() = runBlocking {
        val provider = Robolectric.setupContentProvider(FakeMediaProvider::class.java, "media")
        val exporter = exporter()
        assertFalse(exporter.requiresDestinationPicker())

        val result = exporter.saveToGallery(jpegBytes, "emaki_1_3.jpg", "image/jpeg")

        assertTrue("result=$result", result is AppResult.Success)
        val inserted = provider.inserts.single()
        assertEquals("emaki_1_3.jpg", inserted.getAsString(MediaStore.Images.Media.DISPLAY_NAME))
        assertEquals("image/jpeg", inserted.getAsString(MediaStore.Images.Media.MIME_TYPE))
        assertEquals("Pictures/Emaki", inserted.getAsString(MediaStore.Images.Media.RELATIVE_PATH))
        assertEquals(1, inserted.getAsInteger(MediaStore.Images.Media.IS_PENDING))
        assertEquals(0, provider.updates.single().getAsInteger(MediaStore.Images.Media.IS_PENDING))
        val uri = Uri.withAppendedPath(
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            "1",
        )
        assertArrayEquals(jpegBytes, provider.bytesFor(uri))
        assertTrue(provider.deleted.isEmpty())
    }

    @Test
    @Config(sdk = [36])
    fun saveToGalleryReportsStorageFailureWhenInsertFails() = runBlocking {
        val provider = Robolectric.setupContentProvider(FakeMediaProvider::class.java, "media")
        provider.failInsert = true

        val result = exporter().saveToGallery(jpegBytes, "emaki_1_3.jpg", "image/jpeg")

        val error = (result as AppResult.Failure).error
        assertTrue(error is AppError.Storage)
        assertEquals("media_store_insert_failed", (error as AppError.Storage).detail)
    }

    @Test
    @Config(sdk = [26])
    fun legacyApiRequiresDestinationPickerAndWritesDocumentUri() = runBlocking {
        val provider = Robolectric.setupContentProvider(FakeMediaProvider::class.java, "documents")
        val exporter = exporter()
        assertTrue(exporter.requiresDestinationPicker())

        val uri = Uri.parse("content://documents/document/1")
        val result = exporter.saveToDocument(uri, jpegBytes, "image/jpeg")

        assertTrue("result=$result", result is AppResult.Success)
        assertArrayEquals(jpegBytes, provider.bytesFor(uri))
    }

    @Test
    @Config(sdk = [26])
    fun saveToDocumentReportsFailureWhenDestinationCannotBeOpened() = runBlocking {
        val result = exporter().saveToDocument(
            Uri.parse("content://missing/document/1"),
            jpegBytes,
            "image/jpeg",
        )
        assertTrue((result as AppResult.Failure).error is AppError.Storage)
    }

    @Test
    @Config(sdk = [36])
    fun shareWritesCacheFileAndStartsChooserWithGrant() = runBlocking {
        val uri = Uri.parse("content://com.emaki.feature.reader.test.reader.fileprovider/reader_share/emaki_1_3.jpg")
        val exporter = exporter { uri }
        val result = exporter.share(jpegBytes, "emaki_1_3.jpg", "image/jpeg")

        assertTrue("result=$result", result is AppResult.Success)
        val sharedFile = File(File(context.cacheDir, "reader_share"), "emaki_1_3.jpg")
        assertTrue(sharedFile.isFile)
        assertArrayEquals(jpegBytes, sharedFile.readBytes())

        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val chooser = shadowOf(app).nextStartedActivity
        assertNotNull(chooser)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/jpeg", send.type)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        @Suppress("DEPRECATION")
        val stream = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        assertEquals(uri, stream)
    }
}
