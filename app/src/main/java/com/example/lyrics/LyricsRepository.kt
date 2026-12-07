package com.example.lyrics

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.example.data.model.Track
import java.io.File
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LrcLine(
    val timestampMs: Long,
    val text: String,
)

data class ParsedLyrics(
    val lines: List<LrcLine>,
    val isSynced: Boolean,
    val sourceLabel: String = "",
    val rawText: String = "",
)

object LrcParser {

    private val TIME_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_TAG_REGEX = Regex("""\[offset:([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val METADATA_TAG_REGEX = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(raw: String, sourceLabel: String = ""): ParsedLyrics? {
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isBlank()) return null

        var offsetMs = 0L
        val syncedEntries = mutableListOf<LrcLine>()
        val plainLines = mutableListOf<LrcLine>()

        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val offsetMatch = OFFSET_TAG_REGEX.matchEntire(line)
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            val timeMatches = TIME_TAG_REGEX.findAll(line).toList()
            if (timeMatches.isNotEmpty()) {
                val lyricText = TIME_TAG_REGEX.replace(line, "").trim()
                if (lyricText.isNotEmpty()) {
                    for (match in timeMatches) {
                        val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                        val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                        val fracStr = match.groupValues.getOrNull(3).orEmpty()
                        val millis = when (fracStr.length) {
                            0 -> 0L
                            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                            else -> (fracStr.take(3).toLongOrNull() ?: 0L)
                        }
                        val totalMs = ((minutes * 60_000L) + (seconds * 1_000L) + millis + offsetMs)
                            .coerceAtLeast(0L)
                        syncedEntries.add(LrcLine(timestampMs = totalMs, text = lyricText))
                    }
                }
            } else if (!METADATA_TAG_REGEX.matches(line)) {
                plainLines.add(LrcLine(timestampMs = -1L, text = line))
            }
        }

        if (syncedEntries.isNotEmpty()) {
            val sorted = syncedEntries.sortedBy { it.timestampMs }
            return ParsedLyrics(
                lines = sorted,
                isSynced = true,
                sourceLabel = sourceLabel,
                rawText = normalized,
            )
        }

        if (plainLines.isNotEmpty()) {
            return ParsedLyrics(
                lines = plainLines,
                isSynced = false,
                sourceLabel = sourceLabel,
                rawText = normalized,
            )
        }
        return null
    }

    fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (lines.first().timestampMs < 0L) return -1
        var low = 0
        var high = lines.lastIndex
        var active = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs) {
                active = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return active
    }
}

class LyricsLoader(private val context: Context) {

    suspend fun resolveForTrack(
        track: Track,
        savedRawLyrics: String?,
    ): ParsedLyrics? = withContext(Dispatchers.IO) {
        if (!savedRawLyrics.isNullOrBlank()) {
            LrcParser.parse(savedRawLyrics, sourceLabel = "Saved")?.let { return@withContext it }
        }

        findCompanionLrc(track)?.let { lrcText ->
            LrcParser.parse(lrcText, sourceLabel = ".lrc")?.let { return@withContext it }
        }

        extractEmbeddedLyrics(track)?.let { embedded ->
            LrcParser.parse(embedded, sourceLabel = "Tag")?.let { return@withContext it }
        }

        null
    }

    suspend fun readTextFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytesBounded(MAX_LRC_BYTES)
                decodeTextBestEffort(bytes).takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun findCompanionLrc(track: Track): String? {
        val uri = runCatching { Uri.parse(track.uriString) }.getOrNull() ?: return null
        val filePath: String? = when (uri.scheme) {
            "file" -> uri.path
            "content" -> resolveMediaStorePath(uri)
            else -> null
        }
        if (filePath.isNullOrBlank()) return null
        val audioFile = File(filePath)
        val dotIdx = audioFile.name.lastIndexOf('.')
        val baseName = if (dotIdx > 0) audioFile.name.substring(0, dotIdx) else audioFile.name
        val parent = audioFile.parentFile ?: return null
        val candidates = listOf(
            File(parent, "$baseName.lrc"),
            File(parent, "$baseName.LRC"),
            File(parent, "$baseName.txt"),
        )
        for (candidate in candidates) {
            if (candidate.isFile && candidate.canRead() && candidate.length() in 1L..MAX_LRC_BYTES) {
                val content = runCatching { decodeTextBestEffort(candidate.readBytes()) }.getOrNull()
                if (!content.isNullOrBlank()) return content
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun resolveMediaStorePath(uri: Uri): String? {
        if (uri.authority != MediaStore.AUTHORITY) return null
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.DATA),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    if (col >= 0) cursor.getString(col) else null
                } else null
            }
        }.getOrNull()
    }

    private fun extractEmbeddedLyrics(track: Track): String? {
        val uri = runCatching { Uri.parse(track.uriString) }.getOrNull() ?: return null
        if (uri.scheme == "android.resource") return null
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val header = stream.readBytesBounded(MAX_EMBEDDED_SCAN_BYTES)
                if (header.size < 16) return@use null
                parseId3v2Uslt(header)
                    ?: parseVorbisCommentLyrics(header)
                    ?: parseMp4LyricsAtom(header)
            }
        }.getOrNull()
    }

    private fun parseId3v2Uslt(bytes: ByteArray): String? {
        if (bytes.size < 10) return null
        if (bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) {
            return null
        }
        val majorVersion = bytes[3].toInt() and 0xFF
        val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
            ((bytes[7].toInt() and 0x7F) shl 14) or
            ((bytes[8].toInt() and 0x7F) shl 7) or
            (bytes[9].toInt() and 0x7F)
        val endOffset = minOf(bytes.size, 10 + tagSize)
        var pos = 10
        if (majorVersion < 3) return null

        while (pos + 10 <= endOffset) {
            val frameId = String(bytes, pos, 4, StandardCharsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break
            val frameSize = if (majorVersion >= 4) {
                ((bytes[pos + 4].toInt() and 0x7F) shl 21) or
                    ((bytes[pos + 5].toInt() and 0x7F) shl 14) or
                    ((bytes[pos + 6].toInt() and 0x7F) shl 7) or
                    (bytes[pos + 7].toInt() and 0x7F)
            } else {
                ((bytes[pos + 4].toInt() and 0xFF) shl 24) or
                    ((bytes[pos + 5].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 6].toInt() and 0xFF) shl 8) or
                    (bytes[pos + 7].toInt() and 0xFF)
            }
            pos += 10
            if (frameSize <= 0 || pos + frameSize > endOffset) break

            if (frameId == "USLT" && frameSize > 4) {
                val encoding = bytes[pos].toInt() and 0xFF
                val payloadStart = pos + 4 // skip encoding(1) + language(3)
                val charset: Charset = when (encoding) {
                    1 -> StandardCharsets.UTF_16
                    2 -> StandardCharsets.UTF_16BE
                    3 -> StandardCharsets.UTF_8
                    else -> StandardCharsets.ISO_8859_1
                }
                val isTwoByte = encoding == 1 || encoding == 2
                var textStart = payloadStart
                if (isTwoByte) {
                    while (textStart + 1 < pos + frameSize) {
                        if (bytes[textStart] == 0.toByte() && bytes[textStart + 1] == 0.toByte()) {
                            textStart += 2
                            break
                        }
                        textStart += 2
                    }
                } else {
                    while (textStart < pos + frameSize && bytes[textStart] != 0.toByte()) {
                        textStart++
                    }
                    if (textStart < pos + frameSize && bytes[textStart] == 0.toByte()) {
                        textStart++
                    }
                }
                if (textStart < pos + frameSize) {
                    val text = String(bytes, textStart, (pos + frameSize) - textStart, charset)
                        .trim('\u0000', ' ', '\n', '\r')
                    if (text.isNotBlank()) return text
                }
            }
            pos += frameSize
        }
        return null
    }

    private fun parseVorbisCommentLyrics(bytes: ByteArray): String? {
        val text = String(bytes, StandardCharsets.UTF_8)
        for (key in listOf("LYRICS=", "UNSYNCEDLYRICS=", "lyrics=", "unsyncedlyrics=")) {
            val idx = text.indexOf(key)
            if (idx >= 4) {
                // In Vorbis comment / FLAC block, 4-byte little-endian length precedes key=value
                val rawByteIdx = findAsciiBytesIndex(bytes, key.toByteArray(StandardCharsets.US_ASCII))
                if (rawByteIdx >= 4) {
                    val len = (bytes[rawByteIdx - 4].toInt() and 0xFF) or
                        ((bytes[rawByteIdx - 3].toInt() and 0xFF) shl 8) or
                        ((bytes[rawByteIdx - 2].toInt() and 0xFF) shl 16) or
                        ((bytes[rawByteIdx - 1].toInt() and 0xFF) shl 24)
                    if (len in (key.length + 1)..256_000 && rawByteIdx + len <= bytes.size) {
                        val valueStart = rawByteIdx + key.length
                        val valueLen = len - key.length
                        val extracted = String(bytes, valueStart, valueLen, StandardCharsets.UTF_8).trim()
                        if (extracted.isNotBlank()) return extracted
                    }
                }
            }
        }
        return null
    }

    private fun parseMp4LyricsAtom(bytes: ByteArray): String? {
        val marker = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
        val idx = findAsciiBytesIndex(bytes, marker)
        if (idx < 0 || idx + 20 >= bytes.size) return null
        val dataMarker = "data".toByteArray(StandardCharsets.US_ASCII)
        val dataIdx = findAsciiBytesIndex(bytes, dataMarker, startFrom = idx)
        if (dataIdx < 4 || dataIdx + 12 >= bytes.size) return null
        val atomSize = ((bytes[dataIdx - 4].toInt() and 0xFF) shl 24) or
            ((bytes[dataIdx - 3].toInt() and 0xFF) shl 16) or
            ((bytes[dataIdx - 2].toInt() and 0xFF) shl 8) or
            (bytes[dataIdx - 1].toInt() and 0xFF)
        val textStart = dataIdx + 12 // 'data'(4) + type(4) + locale(4)
        val textLen = atomSize - 16
        if (textLen <= 0 || textStart + textLen > bytes.size) return null
        return String(bytes, textStart, textLen, StandardCharsets.UTF_8)
            .trim('\u0000', ' ', '\n', '\r')
            .takeIf { it.isNotBlank() }
    }

    private fun findAsciiBytesIndex(haystack: ByteArray, needle: ByteArray, startFrom: Int = 0): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        outer@ for (i in startFrom..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun decodeTextBestEffort(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        return String(bytes, StandardCharsets.UTF_8)
    }

    companion object {
        private const val MAX_LRC_BYTES = 512 * 1024
        private const val MAX_EMBEDDED_SCAN_BYTES = 384 * 1024
    }
}

private fun java.io.InputStream.readBytesBounded(maxBytes: Int): ByteArray {
    val buffer = ByteArray(8192)
    val out = java.io.ByteArrayOutputStream()
    var remaining = maxBytes
    while (remaining > 0) {
        val read = read(buffer, 0, minOf(buffer.size, remaining))
        if (read <= 0) break
        out.write(buffer, 0, read)
        remaining -= read
    }
    return out.toByteArray()
}
