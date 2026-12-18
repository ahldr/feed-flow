package com.prof18.feedflow.android.readermode

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.IOException

class LocalReaderFontStoreTest {
    @Test
    fun `copies a TrueType font without changing its bytes`() {
        val bytes = byteArrayOf(0, 1, 0, 0, 5, 6, 7)
        val output = ByteArrayOutputStream()

        copyReaderFont(ByteArrayInputStream(bytes), output)

        assertArrayEquals(bytes, output.toByteArray())
    }

    @Test
    fun `rejects truncated headers`() {
        assertThrows(IOException::class.java) {
            copyReaderFont(ByteArrayInputStream(byteArrayOf(0, 1)), ByteArrayOutputStream())
        }
    }

    @Test
    fun `rejects files that are not TrueType fonts`() {
        assertThrows(IOException::class.java) {
            copyReaderFont(ByteArrayInputStream("text".toByteArray()), ByteArrayOutputStream())
        }
    }

    @Test
    fun `rejects fonts larger than eight mebibytes`() {
        val bytes = ByteArray(8 * 1024 * 1024 + 1)
        bytes[1] = 1

        assertThrows(IOException::class.java) {
            copyReaderFont(ByteArrayInputStream(bytes), ByteArrayOutputStream())
        }
    }

    @Test
    fun `accepts a font exactly at the size limit`() {
        val bytes = ByteArray(8 * 1024 * 1024)
        bytes[1] = 1
        val output = ByteArrayOutputStream()

        copyReaderFont(ByteArrayInputStream(bytes), output)

        assertArrayEquals(bytes, output.toByteArray())
    }

    @Test
    fun `makes progress when a provider returns an empty read`() {
        val bytes = byteArrayOf(0, 1, 0, 0, 5, 6, 7)
        val input = object : FilterInputStream(ByteArrayInputStream(bytes)) {
            private var emptyRead = true

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (emptyRead) {
                    emptyRead = false
                    return 0
                }
                return super.read(buffer, offset, length)
            }
        }
        val output = ByteArrayOutputStream()

        copyReaderFont(input, output)

        assertArrayEquals(bytes, output.toByteArray())
    }
}
