package com.prof18.feedflow.android.readermode

import org.junit.Assert.assertTrue
import org.junit.Test

class LocalReaderFontJsTest {
    @Test
    fun `local font updates the same style elements as bundled fonts`() {
        val script = localReaderFontJs(byteArrayOf(0, 1, 2, 3))

        assertTrue(script.contains("__feedflow_font_face_style"))
        assertTrue(script.contains("__feedflow_font_family_style"))
        assertTrue(script.contains("data:font/ttf;base64,AAECAw=="))
        assertTrue(script.contains("body, #__content, h1, h2, h3, h4, h5, h6"))
    }
}
