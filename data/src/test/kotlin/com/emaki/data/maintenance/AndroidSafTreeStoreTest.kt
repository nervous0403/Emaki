package com.emaki.data.maintenance

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class AndroidSafTreeStoreTest {
    private lateinit var store: AndroidSafTreeStore

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        store = AndroidSafTreeStore(app)
    }

    @Test
    fun invalidUrisFailGracefullyInsteadOfThrowing() = runBlocking {
        assertNull(store.ensureDirectory("not-a-tree-uri", "Emaki"))
        assertNull(store.ensureDirectory("content://authority/document/only-doc", "Emaki"))
        assertFalse(store.writeFile("invalid", "page_0001.jpg", "image/jpeg", byteArrayOf(1)))
        assertNull(store.readFile("content://authority/document/only-doc", "page_0001.jpg"))
        assertFalse(store.deleteDirectory("invalid"))
    }

    @Test
    fun unbackedDocumentTreeReportsUnavailableWithoutCrashing() = runBlocking {
        val treeUri = "content://com.emaki.test.unknown.provider/tree/primary%3AEmaki"
        assertNull(store.ensureDirectory(treeUri, "Emaki"))
        assertFalse(
            store.writeFile(
                "$treeUri/document/primary%3AEmaki%2FEmaki",
                "page_0001.jpg",
                "image/jpeg",
                byteArrayOf(1, 2, 3),
            ),
        )
        assertNull(store.readFile("$treeUri/document/primary%3AEmaki%2FEmaki", "page_0001.jpg"))
        assertFalse(store.deleteDirectory("$treeUri/document/primary%3AEmaki%2FEmaki"))
    }
}
