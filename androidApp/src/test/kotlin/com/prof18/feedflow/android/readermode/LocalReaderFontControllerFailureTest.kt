package com.prof18.feedflow.android.readermode

import android.net.Uri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class LocalReaderFontControllerFailureTest {
    @Test
    fun `selection failures are reported without crashing`() = runTest {
        val store = FakeLocalReaderFontStorage()
        store.selectBlock = { throw IOException("Storage unavailable") }
        var failures = 0
        val controller = controller(store, onSelectionFailed = { failures++ })

        controller.select("font")
        advanceUntilIdle()

        assertEquals(1, failures)
        assertNull(controller.state.selectedId)
    }

    @Test
    fun `new selection cancels an older operation without reporting failure`() = runTest {
        val store = FakeLocalReaderFontStorage()
        store.selectBlock = { id ->
            if (id != null) awaitCancellation()
            LocalReaderFontState(emptyList(), null)
        }
        var failures = 0
        val controller = controller(store, onSelectionFailed = { failures++ })

        controller.select("font")
        runCurrent()
        controller.clear()
        advanceUntilIdle()

        assertEquals(0, failures)
        assertNull(controller.state.selectedId)
    }

    @Test
    fun `late initial load does not overwrite a newer choice`() = runTest {
        val store = FakeLocalReaderFontStorage()
        val pending = CompletableDeferred<LocalReaderFontState>()
        store.loadBlock = { pending.await() }
        val controller = controller(store)

        val loading = launch { controller.load() }
        runCurrent()
        controller.clear()
        pending.complete(LocalReaderFontState(emptyList(), "stale"))
        loading.join()
        advanceUntilIdle()

        assertNull(controller.state.selectedId)
    }

    private fun kotlinx.coroutines.CoroutineScope.controller(
        store: LocalReaderFontStorage,
        onSelectionFailed: () -> Unit = { error("Unexpected selection failure") },
    ): LocalReaderFontController = LocalReaderFontController(
        store = store,
        scope = this,
        onCustomFontChosen = {},
        onRestoreBuiltIn = {},
        onImportFailed = { error("Unexpected import failure") },
        onRemoveFailed = { error("Unexpected remove failure") },
        onUnavailable = { error("Unexpected unavailable font") },
        onSelectionFailed = onSelectionFailed,
    )
}

private class FakeLocalReaderFontStorage : LocalReaderFontStorage {
    var loadBlock: suspend () -> LocalReaderFontState = { LocalReaderFontState(emptyList(), null) }
    var selectBlock: suspend (String?) -> LocalReaderFontState = { LocalReaderFontState(emptyList(), it) }

    override suspend fun load(): LocalReaderFontState = loadBlock()
    override suspend fun select(id: String?): LocalReaderFontState = selectBlock(id)
    override suspend fun import(uri: Uri): LocalReaderFontState = error("Unexpected import")
    override suspend fun remove(id: String): LocalReaderFontState = error("Unexpected removal")
    override suspend fun read(font: LocalReaderFont): ByteArray = error("Unexpected read")
}
