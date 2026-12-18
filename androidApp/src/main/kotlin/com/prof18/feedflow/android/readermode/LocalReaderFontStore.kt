package com.prof18.feedflow.android.readermode

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.prof18.feedflow.core.utils.DispatcherProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

internal class LocalReaderFontStore(
    context: Context,
    private val dispatcherProvider: DispatcherProvider,
) : LocalReaderFontStorage {
    private val appContext = context.applicationContext
    private val directory get() = File(appContext.noBackupFilesDir, "reader-imported-fonts")
    private val preferences get() = appContext.getSharedPreferences("reader-imported-fonts", Context.MODE_PRIVATE)

    override suspend fun load(): LocalReaderFontState = withContext(dispatcherProvider.io) {
        sharedLock.withLock { loadState() }
    }

    override suspend fun import(uri: Uri): LocalReaderFontState = withContext(dispatcherProvider.io) {
        sharedLock.withLock {
            require(uri.scheme == "content")
            val state = loadState()
            require(state.fonts.count { it.id != ET_BOOK_ID } < MAX_IMPORTED_FONTS)
            check(directory.isDirectory || directory.mkdirs())
            val id = UUID.randomUUID().toString()
            val destination = File(directory, "$id.ttf")
            try {
                val stream = appContext.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open font")
                stream.use { input -> destination.outputStream().use { output -> copyReaderFont(input, output) } }
                Typeface.Builder(destination).build()
                val name = displayName(uri)
                val fonts = state.fonts + LocalReaderFont(id, name, destination)
                saveFonts(fonts, id)
                LocalReaderFontState(fonts, id)
            } catch (error: Exception) {
                destination.delete()
                throw error
            }
        }
    }

    override suspend fun select(id: String?): LocalReaderFontState = withContext(dispatcherProvider.io) {
        sharedLock.withLock {
            val state = loadState()
            val selected = id?.takeIf { candidate -> state.fonts.any { it.id == candidate } }
            saveFonts(state.fonts, selected)
            state.copy(selectedId = selected)
        }
    }

    override suspend fun remove(id: String): LocalReaderFontState = withContext(dispatcherProvider.io) {
        sharedLock.withLock {
            val state = loadState()
            val font = state.fonts.firstOrNull { it.id == id && it.canRemove } ?: return@withLock state
            if (!font.file.delete() && font.file.exists()) throw IOException("Cannot remove font")
            val fonts = state.fonts.filterNot { it.id == id }
            val selected = state.selectedId?.takeUnless { it == id }
            saveFonts(fonts, selected)
            LocalReaderFontState(fonts, selected)
        }
    }

    override suspend fun read(font: LocalReaderFont): ByteArray = withContext(dispatcherProvider.io) {
        sharedLock.withLock {
            val state = loadState()
            val saved = state.fonts.firstOrNull { it.id == font.id } ?: throw IOException("Font not found")
            saved.file.readBytes()
        }
    }

    private fun loadState(): LocalReaderFontState {
        val entries = runCatching { JSONArray(preferences.getString(FONTS_KEY, "[]")) }.getOrDefault(JSONArray())
        val fonts = buildList {
            runCatching { loadEtBook() }.getOrNull()?.let(::add)
            for (index in 0 until entries.length()) {
                readStoredFont(entries.optJSONObject(index))?.let(::add)
            }
        }
        val selected = preferences.getString(SELECTED_KEY, null)?.takeIf { candidate ->
            fonts.any { it.id == candidate }
        }
        return LocalReaderFontState(fonts, selected)
    }

    private fun readStoredFont(entry: JSONObject?): LocalReaderFont? {
        entry ?: return null
        val id = runCatching { UUID.fromString(entry.optString("id")).toString() }.getOrNull() ?: return null
        val name = entry.optString("name").takeIf { it.isNotBlank() } ?: return null
        val file = File(directory, "$id.ttf")
        return if (file.isFile) LocalReaderFont(id, name, file) else null
    }

    private fun saveFonts(fonts: List<LocalReaderFont>, selectedId: String?) {
        val entries = JSONArray()
        fonts.filter { it.id != ET_BOOK_ID }.forEach { font ->
            entries.put(JSONObject().put("id", font.id).put("name", font.name))
        }
        check(preferences.edit().putString(FONTS_KEY, entries.toString()).putString(SELECTED_KEY, selectedId).commit())
    }

    private fun displayName(uri: Uri): String {
        val name = appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        return (name ?: "font.ttf").substringAfterLast('/').substringAfterLast('\\').take(MAX_FONT_NAME_LENGTH)
            .ifBlank { "font.ttf" }
    }

    private fun loadEtBook(): LocalReaderFont {
        val fontDirectory = File(appContext.cacheDir, "reader-local-fonts")
        check(fontDirectory.isDirectory || fontDirectory.mkdirs())
        val destination = File(fontDirectory, "et-book.ttf")
        if (!destination.isFile) {
            val temporary = File.createTempFile("et-book-", ".tmp", fontDirectory)
            try {
                appContext.assets.open("reader-fonts/ETBook-Roman.ttf").use { input ->
                    temporary.outputStream().use { output -> copyReaderFont(input, output) }
                }
                check(temporary.renameTo(destination))
            } finally {
                temporary.delete()
            }
        }
        return LocalReaderFont(ET_BOOK_ID, "ET Book", destination, canRemove = false)
    }

    private companion object {
        val sharedLock = Mutex()
    }
}

internal fun copyReaderFont(input: InputStream, output: OutputStream) {
    val header = ByteArray(4)
    for (index in header.indices) {
        val byte = input.read()
        if (byte < 0) throw IOException("Font is too short")
        header[index] = byte.toByte()
    }
    if (!header.contentEquals(byteArrayOf(0, 1, 0, 0))) throw IOException("Not a TrueType font")
    output.write(header)
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var size = header.size
    var count = readFontChunk(input, buffer)
    while (count >= 0) {
        size = writeFontChunk(output, buffer, count, size)
        count = readFontChunk(input, buffer)
    }
}

private fun readFontChunk(input: InputStream, buffer: ByteArray): Int {
    val count = input.read(buffer)
    if (count != 0) return count
    val byte = input.read()
    if (byte < 0) return -1
    buffer[0] = byte.toByte()
    return 1
}

private fun writeFontChunk(output: OutputStream, buffer: ByteArray, count: Int, previousSize: Int): Int {
    val size = previousSize + count
    if (size > MAX_FONT_BYTES) throw IOException("Font is too large")
    output.write(buffer, 0, count)
    return size
}

internal interface LocalReaderFontStorage {
    suspend fun load(): LocalReaderFontState
    suspend fun import(uri: Uri): LocalReaderFontState
    suspend fun select(id: String?): LocalReaderFontState
    suspend fun remove(id: String): LocalReaderFontState
    suspend fun read(font: LocalReaderFont): ByteArray
}

internal data class LocalReaderFont(
    val id: String,
    val name: String,
    val file: File,
    val canRemove: Boolean = true,
)

internal data class LocalReaderFontState(val fonts: List<LocalReaderFont>, val selectedId: String?)

private const val FONTS_KEY = "fonts"
private const val SELECTED_KEY = "selected"
private const val ET_BOOK_ID = "et-book"
private const val MAX_IMPORTED_FONTS = 20
private const val MAX_FONT_NAME_LENGTH = 100
private const val MAX_FONT_BYTES = 8 * 1024 * 1024
