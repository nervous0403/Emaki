package com.emaki.app.perf

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.emaki.core.common.result.AppResult
import com.emaki.feature.reader.AndroidReaderImageExporter
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device verification of the E5-04 original-image export path: MediaStore insert on API 29+
 * and FileProvider share hand-off. Runs on the connected emulator/device (API 35 emulator in this
 * environment; the API 26–28 SAF path is covered by Robolectric tests). The share step writes the
 * cache file, launches the system chooser (verified in logcat) and checks the FileProvider URI is
 * readable through the content resolver.
 */
@RunWith(AndroidJUnit4::class)
class ReaderImageExporterInstrumentedTest {
    @Test
    fun saveToGalleryAndShareProduceReadableImages(): Unit {
        // A resumed activity keeps the app foreground so the system chooser start is allowed.
        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        try {
            runBlocking { verifyExport() }
        } finally {
            scenario.close()
        }
    }

    private suspend fun verifyExport() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val exporter = AndroidReaderImageExporter(context)
        val bytes = jpegBytes()
        val fileName = "emaki_e5_04_export_test.jpg"

        val saved = exporter.saveToGallery(bytes, fileName, "image/jpeg")
        assertTrue("saveToGallery failed: $saved", saved is AppResult.Success)

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        var savedUri: Uri? = null
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME),
            "${MediaStore.Images.Media.DISPLAY_NAME} = ?",
            arrayOf(fileName),
            "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                savedUri = Uri.withAppendedPath(collection, id.toString())
            }
        }
        assertNotNull("MediaStore entry $fileName was not found", savedUri)
        val galleryBytes = context.contentResolver.openInputStream(savedUri!!)?.use { it.readBytes() }
        assertArrayEquals(bytes, galleryBytes)
        context.contentResolver.delete(savedUri!!, null, null)

        val shared = exporter.share(bytes, fileName, "image/jpeg")
        assertTrue("share failed: $shared", shared is AppResult.Success)
        val shareFile = File(File(context.cacheDir, "reader_share"), fileName)
        assertTrue("share cache file missing", shareFile.isFile)
        assertArrayEquals(bytes, shareFile.readBytes())

        // The same authority the exporter hands to the chooser must serve the shared bytes.
        val authority = "${context.packageName}.reader.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, shareFile)
        assertTrue(uri.toString().startsWith("content://$authority/"))
        val sharedBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        assertArrayEquals(bytes, sharedBytes)
        shareFile.delete()
        Unit
    }

    private fun jpegBytes(): ByteArray {
        val bitmap = Bitmap.createBitmap(320, 480, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(236, 230, 216))
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bitmap.recycle()
        return out.toByteArray()
    }
}
