package com.prof18.feedflow.android.readermode

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.prof18.feedflow.core.utils.DispatcherProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class LocalReaderFontControllerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Test
    fun `import select clear and remove update state and callbacks`() = runTest {
        val uri = Uri.parse("content://fonts.test/controller.ttf")
        val bytes = requireNotNull(javaClass.classLoader?.getResourceAsStream("reader-fonts/Literata-VF.ttf"))
            .use { it.readBytes() }
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(bytes))
        var chosen = 0
        var restored = 0
        val controller = LocalReaderFontController(
            store = LocalReaderFontStore(context, dispatchers),
            scope = this,
            onCustomFontChosen = { chosen++ },
            onRestoreBuiltIn = { restored++ },
            onImportFailed = { error("Unexpected import failure") },
            onRemoveFailed = { error("Unexpected remove failure") },
            onUnavailable = { error("Unexpected unavailable font") },
            onSelectionFailed = { error("Unexpected selection failure") },
        )
        controller.load()

        controller.importFonts(listOf(uri))
        advanceUntilIdle()
        val id = requireNotNull(controller.state.selectedId)
        assertEquals(1, chosen)
        controller.clear()
        advanceUntilIdle()
        assertNull(controller.state.selectedId)
        controller.select(id)
        advanceUntilIdle()
        assertEquals(id, controller.state.selectedId)
        controller.remove(id)
        advanceUntilIdle()
        assertNull(controller.state.selectedId)
        assertEquals(1, restored)
        assertTrue(controller.state.fonts.none { it.id == id })
    }

    @Test
    fun `invalid import reports an error without changing selection`() = runTest {
        val uri = Uri.parse("content://fonts.test/invalid-controller.ttf")
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream("bad".toByteArray()))
        var failures = 0
        val controller = LocalReaderFontController(
            store = LocalReaderFontStore(context, dispatchers),
            scope = this,
            onCustomFontChosen = { error("Unexpected font selection") },
            onRestoreBuiltIn = { error("Unexpected restore") },
            onImportFailed = { failures++ },
            onRemoveFailed = { error("Unexpected remove failure") },
            onUnavailable = { error("Unexpected unavailable font") },
            onSelectionFailed = { error("Unexpected selection failure") },
        )
        controller.load()
        val before = controller.state

        controller.importFonts(listOf(uri))
        advanceUntilIdle()

        assertEquals(1, failures)
        assertEquals(before, controller.state)
    }
}
