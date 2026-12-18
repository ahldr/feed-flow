package com.prof18.feedflow.android.readermode

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.prof18.feedflow.android.ui.utils.LocalFeedFlowStrings
import com.prof18.feedflow.core.utils.DispatcherProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun rememberLocalReaderFontControls(
    onCustomFontChosen: () -> Unit,
    onRestoreBuiltIn: () -> Unit,
): LocalReaderFontControls {
    val context = LocalContext.current
    val strings = LocalFeedFlowStrings.current
    val dispatcherProvider = koinInject<DispatcherProvider>()
    val scope = rememberCoroutineScope()
    val latestOnCustomFontChosen by rememberUpdatedState(onCustomFontChosen)
    val latestOnRestoreBuiltIn by rememberUpdatedState(onRestoreBuiltIn)
    val latestStrings by rememberUpdatedState(strings)
    val store = remember(context, dispatcherProvider) { LocalReaderFontStore(context, dispatcherProvider) }
    val controller = remember(store, scope, context) {
        LocalReaderFontController(
            store = store,
            scope = scope,
            onCustomFontChosen = { latestOnCustomFontChosen() },
            onRestoreBuiltIn = { latestOnRestoreBuiltIn() },
            onImportFailed = {
                Toast.makeText(context, latestStrings.readerFontImportFailed, Toast.LENGTH_LONG).show()
            },
            onRemoveFailed = {
                Toast.makeText(context, latestStrings.readerFontRemoveFailed, Toast.LENGTH_LONG).show()
            },
            onUnavailable = {
                Toast.makeText(context, latestStrings.readerFontUnavailable, Toast.LENGTH_LONG).show()
            },
            onSelectionFailed = {
                Toast.makeText(context, latestStrings.readerFontSelectionFailed, Toast.LENGTH_LONG).show()
            },
        )
    }
    LaunchedEffect(controller) { controller.load() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        controller.importFonts(it)
    }
    return LocalReaderFontControls(
        controller = controller,
        importFonts = {
            launcher.launch(arrayOf("font/ttf", "font/sfnt", "application/x-font-ttf", "application/octet-stream"))
        },
    )
}

internal class LocalReaderFontController(
    val store: LocalReaderFontStorage,
    private val scope: CoroutineScope,
    private val onCustomFontChosen: () -> Unit,
    private val onRestoreBuiltIn: () -> Unit,
    private val onImportFailed: () -> Unit,
    private val onRemoveFailed: () -> Unit,
    private val onUnavailable: () -> Unit,
    private val onSelectionFailed: () -> Unit,
) {
    var state by mutableStateOf(LocalReaderFontState(emptyList(), null))
        private set
    private var mutation: Job? = null
    private var revision = 0

    suspend fun load() {
        val originalRevision = revision
        try {
            val loaded = store.load()
            if (revision == originalRevision) state = loaded
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            onSelectionFailed()
        }
    }

    fun select(id: String) {
        onCustomFontChosen()
        mutate(onSelectionFailed) { state = store.select(id) }
    }

    fun clear() {
        state = state.copy(selectedId = null)
        mutate(onSelectionFailed) { store.select(null) }
    }

    fun importFonts(uris: List<Uri>) {
        if (uris.isEmpty()) return
        mutate(onImportFailed) {
            var failed = false
            uris.forEach { uri ->
                try {
                    val imported = store.import(uri)
                    onCustomFontChosen()
                    state = imported
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    failed = true
                }
            }
            if (failed) onImportFailed()
        }
    }

    fun remove(id: String) {
        mutate(onRemoveFailed) {
            state = store.remove(id)
            if (state.selectedId == null) onRestoreBuiltIn()
        }
    }

    fun unavailable(id: String) {
        if (state.selectedId != id) return
        clear()
        onRestoreBuiltIn()
        onUnavailable()
    }

    private fun mutate(onFailure: () -> Unit, block: suspend () -> Unit) {
        revision++
        mutation?.cancel()
        mutation = scope.launch {
            try {
                block()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                onFailure()
            }
        }
    }
}

internal data class LocalReaderFontControls(
    val controller: LocalReaderFontController,
    val importFonts: () -> Unit,
)
