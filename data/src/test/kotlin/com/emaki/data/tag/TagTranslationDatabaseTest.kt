package com.emaki.data.tag

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.domain.tag.TagTranslations
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class TagTranslationDatabaseTest {
    @Test
    fun parsesPrefixedEntriesAndResolvesNamespaces() {
        val db = TagTranslationDatabase.parse(
            buildDatabase(
                "f:glasses" to "眼镜",
                "f:big breasts" to "巨乳",
                "n:female" to "女性",
                "o:full color" to "全彩",
                "loc:beach" to "沙滩",
            ),
        )

        assertEquals("眼镜", db.translateTag("female", "glasses"))
        assertEquals("巨乳", db.translateTag("female", "big breasts"))
        assertEquals("全彩", db.translateTag("other", "full color"))
        assertEquals("沙滩", db.translateTag("location", "beach"))
        // Short prefixes resolve like full namespaces.
        assertEquals("眼镜", db.translateTag("f", "glasses"))
        assertEquals("女性", db.translateNamespace("female"))
        assertEquals("女性", db.translateNamespace("f"))
        assertNull(db.translateTag("female", "missing"))
        assertNull(db.translateTag("", "glasses"))
        assertNull(db.translateNamespace("unknown"))
    }

    @Test
    fun malformedInputYieldsEmptyDatabase() {
        val empty = TagTranslationDatabase.parse(byteArrayOf(0, 0))
        assertNull(empty.translateTag("female", "glasses"))
        val garbage = TagTranslationDatabase.parse(byteArrayOf(0, 0, 0, 5, 1, 2, 3))
        assertNull(garbage.translateTag("female", "glasses"))
    }

    @Test
    fun bundledAssetLoadsCommonTranslations() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repository = TagTranslationRepositoryImpl(
            context = context,
            ioDispatcher = Dispatchers.Unconfined,
            scope = scope,
        )
        val translations: TagTranslations = repository.translations.first()
        assertEquals("眼镜", translations.translateTag("female", "glasses"))
        assertEquals("女性", translations.translateNamespace("female"))
    }

    private fun buildDatabase(vararg entries: Pair<String, String>): ByteArray {
        val body = entries.joinToString("\n") { (key, value) ->
            key + "\r" + Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))
        }
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { stream ->
            stream.writeInt(bodyBytes.size)
            stream.write(bodyBytes)
        }
        return out.toByteArray()
    }
}
