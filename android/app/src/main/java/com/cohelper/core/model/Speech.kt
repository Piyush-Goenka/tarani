package com.cohelper.core.model

import kotlinx.serialization.Serializable

// contracts/schemas/stt.schema.json and tts.schema.json.

/** POST /stt. [audio_b64] is a 16 kHz WAV, at most about 1.5 MB decoded. */
@Serializable
data class SttRequest(
    val audio_b64: String,
    /** Always "audio/wav". */
    val mime: String,
    /** null lets the provider detect the language, which is the default. */
    val hint_language: Lang?,
)

@Serializable
data class SttResponse(
    /** "" when nothing was heard. */
    val text: String,
    /** [raw_language] normalized to a reply language, or null when it is none of the eleven. */
    val language: Lang?,
    /** The provider's own code, such as "hin". */
    val raw_language: String?,
    /** 0 to 1. */
    val confidence: Double,
    /** "elevenlabs" or "sarvam". */
    val provider: String,
)

/** POST /tts. [text] is 1 to 600 characters; [speed] is 0.7 to 1.2, and 0.85 by default. */
@Serializable
data class TtsRequest(
    val text: String,
    val language: Lang,
    val speed: Double,
)

@Serializable
data class TtsResponse(
    val audio_b64: String,
    /** "audio/mpeg" or "audio/wav". */
    val mime: String,
    /** "elevenlabs" or "sarvam". */
    val provider: String,
)
