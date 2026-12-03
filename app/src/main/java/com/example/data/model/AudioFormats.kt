package com.example.data.model

import java.util.Locale

object AudioFormats {

    val SUPPORTED_EXTENSIONS: Set<String> = setOf(
        "mp3",
        "flac",
        "wav",
        "wave",
        "m4a",
        "m4b",
        "m4p",
        "m4r",
        "aac",
        "adts",
        "alac",
        "ogg",
        "oga",
        "opus",
        "mka",
        "webm",
        "wma",
        "aiff",
        "aif",
        "aifc",
        "amr",
        "3gp",
        "3ga",
        "ac3",
        "ec3",
        "eac3",
        "mp2",
        "mp1",
        "mid",
        "midi",
        "xmf",
        "mxmf",
    )

    private val SUPPORTED_CONTAINER_MIMES: Set<String> = setOf(
        "application/ogg",
        "application/x-ogg",
        "application/flac",
        "application/x-flac",
        "application/x-matroska",
        "video/webm",
        "video/3gpp",
    )

    val SAF_PICKER_MIME_TYPES: Array<String> = arrayOf(
        "audio/*",
        "application/ogg",
        "application/x-ogg",
        "application/flac",
        "application/x-flac",
        "application/x-matroska",
        "video/webm",
    )

    fun extractExtension(fileNameOrUri: String?): String? {
        if (fileNameOrUri.isNullOrBlank()) return null
        val clean = fileNameOrUri
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('/')
        val dot = clean.lastIndexOf('.')
        if (dot < 0 || dot == clean.lastIndex) return null
        return clean.substring(dot + 1).lowercase(Locale.US)
    }

    fun isSupportedAudio(mimeType: String?, fileNameOrUri: String?): Boolean {
        val normMime = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(';')
        if (normMime != null) {
            if (normMime.startsWith("audio/")) return true
            if (normMime in SUPPORTED_CONTAINER_MIMES) return true
        }
        val ext = extractExtension(fileNameOrUri)
        return ext != null && ext in SUPPORTED_EXTENSIONS
    }

    fun resolveFormatLabel(mimeType: String?, fileNameOrUri: String?): String {
        val ext = extractExtension(fileNameOrUri)
        when (ext) {
            "mp3", "mp2", "mp1" -> return ext.uppercase(Locale.US)
            "flac" -> return "FLAC"
            "wav", "wave" -> return "WAV"
            "m4a", "m4b", "m4p", "m4r" -> return "M4A"
            "aac", "adts" -> return "AAC"
            "alac" -> return "ALAC"
            "ogg", "oga" -> return "OGG"
            "opus" -> return "OPUS"
            "mka" -> return "MKA"
            "webm" -> return "WEBM"
            "wma" -> return "WMA"
            "aiff", "aif", "aifc" -> return "AIFF"
            "amr" -> return "AMR"
            "3gp", "3ga" -> return "3GP"
            "ac3", "ec3", "eac3" -> return ext.uppercase(Locale.US)
            "mid", "midi", "xmf", "mxmf" -> return "MIDI"
        }

        val normMime = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(';') ?: return "AUDIO"
        return when {
            "flac" in normMime -> "FLAC"
            "opus" in normMime -> "OPUS"
            "ogg" in normMime || "vorbis" in normMime -> "OGG"
            "wav" in normMime || "wave" in normMime -> "WAV"
            "aac" in normMime || "adts" in normMime -> "AAC"
            "alac" in normMime -> "ALAC"
            "mp4" in normMime || "m4a" in normMime -> "M4A"
            "mpeg" in normMime || "mp3" in normMime -> "MP3"
            "matroska" in normMime -> "MKA"
            "webm" in normMime -> "WEBM"
            "aiff" in normMime -> "AIFF"
            "wma" in normMime -> "WMA"
            "amr" in normMime -> "AMR"
            "ac3" in normMime || "eac3" in normMime -> "AC3"
            "midi" in normMime -> "MIDI"
            "3gp" in normMime -> "3GP"
            else -> "AUDIO"
        }
    }

    fun extractFolderName(relativePathOrFilePath: String?, fallback: String = "Music"): String {
        val raw = relativePathOrFilePath?.trim()?.replace('\\', '/') ?: return fallback
        if (raw.isBlank()) return fallback
        val withoutFile = if (raw.endsWith("/")) {
            raw.trimEnd('/')
        } else {
            val lastSlash = raw.lastIndexOf('/')
            if (lastSlash > 0) raw.substring(0, lastSlash) else raw
        }
        val segment = withoutFile
            .split('/')
            .lastOrNull { it.isNotBlank() && it != "0" && it != "emulated" && it != "storage" }
        return segment?.takeIf { it.isNotBlank() } ?: fallback
    }

    fun isLikelyRecording(
        relativePathOrFilePath: String?,
        displayName: String?,
        isMusicFlag: Int,
        mimeType: String?,
    ): Boolean {
        val pathLower = (relativePathOrFilePath ?: "").lowercase(Locale.US)
        val nameLower = (displayName ?: "").lowercase(Locale.US)
        val folderKeywords = listOf(
            "record",
            "soundrecorder",
            "voicerecorder",
            "callrecord",
            "voice_note",
            "voicenote",
            "ghiam",
            "ghi_am",
            "ghi âm",
        )
        if (folderKeywords.any { it in pathLower }) return true
        val filePrefixes = listOf("rec_", "recording", "voice_", "call_", "ptt-", "aud-", "ghi_am", "ghiam")
        if (filePrefixes.any { nameLower.startsWith(it) }) return true
        if (isMusicFlag == 0) {
            val fmt = resolveFormatLabel(mimeType, displayName)
            if (fmt == "WAV" || fmt == "AMR" || fmt == "3GP") return true
        }
        return false
    }
}
