package com.prof18.feedflow.android.readermode

import com.prof18.feedflow.shared.domain.getReaderModeStyledHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidReaderEditorialStyleTest {
    @Test
    fun `editorial styles are appended inside the reader stylesheet`() {
        val html = getReaderModeStyledHtml(null, "<p>Article</p>", fontSize = 16).withAndroidReaderEditorialStyle()

        assertTrue(html.contains(androidReaderEditorialStyle))
        assertTrue(html.indexOf(androidReaderEditorialStyle) < html.indexOf("</style>"))
        assertTrue(html.contains("<p>Article</p>"))
    }

    @Test
    fun `documents without a stylesheet remain unchanged`() {
        val html = "<html><body>Article</body></html>"

        assertEquals(html, html.withAndroidReaderEditorialStyle())
    }
}
