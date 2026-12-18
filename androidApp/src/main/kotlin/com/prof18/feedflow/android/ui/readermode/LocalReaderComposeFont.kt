package com.prof18.feedflow.android.ui.readermode

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.prof18.feedflow.android.readermode.LocalReaderFont
import com.prof18.feedflow.core.utils.DispatcherProvider
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
internal fun rememberLocalReaderFontFamily(font: LocalReaderFont): FontFamily {
    val dispatcherProvider = koinInject<DispatcherProvider>()
    val family by produceState<FontFamily?>(null, font.id, font.file) {
        value = withContext(dispatcherProvider.io) {
            runCatching { FontFamily(Font(font.file)) }.getOrNull()
        }
    }
    return family ?: FontFamily.Serif
}
