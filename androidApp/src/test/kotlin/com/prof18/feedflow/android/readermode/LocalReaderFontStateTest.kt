package com.prof18.feedflow.android.readermode

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.prof18.feedflow.core.utils.DispatcherProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class LocalReaderFontStateTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Test
    fun `ET Book is available and cannot be removed`() = runTest {
        val store = LocalReaderFontStore(context, dispatchers)
        val font = requireNotNull(store.load().fonts.firstOrNull { it.id == "et-book" })

        assertFalse(font.canRemove)
        assertTrue(store.read(font).isNotEmpty())
        assertEquals(font.id, store.select(font.id).selectedId)
        assertEquals(font.id, store.remove(font.id).selectedId)
    }

    @Test
    fun `imports multiple fonts as private copies and selects the latest`() = runTest {
        val bytes = requireNotNull(javaClass.classLoader?.getResourceAsStream("reader-fonts/Literata-VF.ttf"))
            .use { it.readBytes() }
        val firstUri = Uri.parse("content://fonts.test/first.ttf")
        val secondUri = Uri.parse("content://fonts.test/second.ttf")
        shadowOf(context.contentResolver).registerInputStream(firstUri, ByteArrayInputStream(bytes))
        shadowOf(context.contentResolver).registerInputStream(secondUri, ByteArrayInputStream(bytes))
        val store = LocalReaderFontStore(context, dispatchers)

        val first = store.import(firstUri)
        val second = store.import(secondUri)

        assertTrue(second.fonts.any { it.id == first.selectedId })
        assertTrue(second.selectedId != first.selectedId)
        val imported = second.fonts.first { it.id == second.selectedId }
        assertTrue(imported.file.path.startsWith(context.noBackupFilesDir.path))
        assertArrayEquals(bytes, store.read(imported))
        assertEquals(second.selectedId, LocalReaderFontStore(context, dispatchers).load().selectedId)
    }

    @Test
    fun `concurrent stores retain both imported fonts`() = runTest {
        val bytes = requireNotNull(javaClass.classLoader?.getResourceAsStream("reader-fonts/Literata-VF.ttf"))
            .use { it.readBytes() }
        val firstUri = Uri.parse("content://fonts.test/concurrent-first.ttf")
        val secondUri = Uri.parse("content://fonts.test/concurrent-second.ttf")
        shadowOf(context.contentResolver).registerInputStream(firstUri, ByteArrayInputStream(bytes))
        shadowOf(context.contentResolver).registerInputStream(secondUri, ByteArrayInputStream(bytes))
        val concurrentDispatchers = object : DispatcherProvider by dispatchers {
            override val io: CoroutineDispatcher = Dispatchers.IO
        }
        val firstStore = LocalReaderFontStore(context, concurrentDispatchers)
        val secondStore = LocalReaderFontStore(context, concurrentDispatchers)

        val results = listOf(
            async { firstStore.import(firstUri) },
            async { secondStore.import(secondUri) },
        ).awaitAll()

        val importedIds = results.mapNotNull { it.selectedId }.toSet()
        val savedIds = firstStore.load().fonts.map { it.id }.toSet()
        assertEquals(2, importedIds.size)
        assertTrue(savedIds.containsAll(importedIds))
    }

    @Test
    fun `rejects invalid imported files without changing selection`() = runTest {
        val uri = Uri.parse("content://fonts.test/invalid.ttf")
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream("invalid".toByteArray()))
        val store = LocalReaderFontStore(context, dispatchers)
        val before = store.load()

        try {
            store.import(uri)
            throw AssertionError("Invalid font was accepted")
        } catch (_: IOException) {
            assertEquals(before, store.load())
        }
    }

    @Test
    fun `selected imported font persists and removal clears selection`() = runTest {
        val id = UUID.randomUUID().toString()
        val directory = File(context.noBackupFilesDir, "reader-imported-fonts")
        directory.mkdirs()
        val file = File(directory, "$id.ttf")
        val bytes = byteArrayOf(0, 1, 0, 0, 3)
        file.writeBytes(bytes)
        val metadata = JSONArray().put(JSONObject().put("id", id).put("name", "My font"))
        context.getSharedPreferences("reader-imported-fonts", Context.MODE_PRIVATE).edit()
            .putString("fonts", metadata.toString()).commit()
        val store = LocalReaderFontStore(context, dispatchers)

        assertEquals(id, store.select(id).selectedId)
        val reopened = LocalReaderFontStore(context, dispatchers).load()
        assertEquals(id, reopened.selectedId)
        assertArrayEquals(bytes, store.read(reopened.fonts.first { it.id == id }))
        assertNull(store.remove(id).selectedId)
        assertFalse(file.exists())
        assertNull(LocalReaderFontStore(context, dispatchers).load().selectedId)
    }

    @Test
    fun `missing fonts cannot remain selected`() = runTest {
        val id = UUID.randomUUID().toString()
        val metadata = JSONArray().put(JSONObject().put("id", id).put("name", "Missing"))
        context.getSharedPreferences("reader-imported-fonts", Context.MODE_PRIVATE).edit()
            .putString("fonts", metadata.toString()).putString("selected", id).commit()

        val state = LocalReaderFontStore(context, dispatchers).load()

        assertNull(state.selectedId)
        assertFalse(state.fonts.any { it.id == id })
    }
}
