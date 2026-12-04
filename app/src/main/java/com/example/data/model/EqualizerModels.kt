package com.example.data.model

import androidx.compose.runtime.Immutable

val EQ_BAND_FREQUENCIES_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

val EQ_BAND_LABELS = listOf(
    "31 Hz",
    "62 Hz",
    "125 Hz",
    "250 Hz",
    "500 Hz",
    "1 kHz",
    "2 kHz",
    "4 kHz",
    "8 kHz",
    "16 kHz",
)

enum class ReverbPresetOption(val fxPreset: Short) {
    NONE(0),
    SMALL_ROOM(1),
    MEDIUM_ROOM(2),
    LARGE_HALL(5),
    PLATE(6),
}

@Immutable
data class EqPreset(
    val id: String,
    val name: String,
    val bandLevelsMb: List<Int>,
    val isCustom: Boolean = false,
    val customDbId: Long = 0L,
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val reverbPreset: ReverbPresetOption = ReverbPresetOption.NONE,
)

@Immutable
data class EqualizerState(
    val enabled: Boolean = false,
    val bandLevelsMb: List<Int> = List(10) { 0 },
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val selectedPresetId: String = "normal",
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0, // 0..900 safe cap
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 0, // 0..1000
    val reverbEnabled: Boolean = false,
    val reverbPreset: ReverbPresetOption = ReverbPresetOption.NONE,
    val balance: Float = 0f, // -1f (Left) .. 0f (Center) .. 1f (Right)
    val eqSupported: Boolean = true,
    val bassBoostSupported: Boolean = true,
    val virtualizerSupported: Boolean = true,
    val virtualizerStrengthSupported: Boolean = true,
    val reverbSupported: Boolean = true,
    val hardwareAttached: Boolean = false,
)

object BuiltInEqPresets {
    val all: List<EqPreset> = listOf(
        EqPreset("normal", "Normal", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
        EqPreset("flat", "Flat", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
        EqPreset("classical", "Classical", listOf(450, 350, 200, 100, -100, -100, 50, 250, 400, 450)),
        EqPreset("dance", "Dance", listOf(550, 450, 250, 0, 100, -150, 150, 350, 450, 400)),
        EqPreset("deep_bass", "Deep Bass", listOf(800, 750, 550, 250, 50, -50, -50, 50, 100, 100), bassBoostStrength = 600),
        EqPreset("hip_hop", "Hip-Hop", listOf(650, 550, 300, 100, -100, -50, 100, 200, 300, 350), bassBoostStrength = 450),
        EqPreset("jazz", "Jazz", listOf(350, 250, 100, 200, -150, -150, 100, 200, 350, 400)),
        EqPreset("pop", "Pop", listOf(-100, 100, 300, 400, 300, 100, -50, 100, 250, 300)),
        EqPreset("rock", "Rock", listOf(450, 350, 200, 50, -150, -100, 150, 350, 500, 550)),
        EqPreset("electronic", "Electronic", listOf(500, 450, 200, 0, -150, 100, 150, 350, 500, 550), virtualizerStrength = 400),
        EqPreset("acoustic", "Acoustic", listOf(300, 250, 150, 100, 200, 150, 250, 300, 250, 150)),
        EqPreset("vocal", "Vocal", listOf(-250, -200, -100, 150, 450, 550, 450, 250, 100, -50)),
        EqPreset("treble_boost", "Treble Boost", listOf(-100, -50, 0, 0, 100, 250, 450, 650, 800, 850)),
        EqPreset("bass_boost", "Bass Boost", listOf(750, 650, 500, 250, 50, 0, 0, 0, 0, 0), bassBoostStrength = 700),
    )

    fun findById(id: String): EqPreset? = all.firstOrNull { it.id == id }
}

fun parseEqBandsCsv(csv: String?): List<Int> {
    return csv?.split(",")
        ?.mapNotNull { it.trim().toIntOrNull() }
        ?.takeIf { it.size == 10 }
        ?: List(10) { 0 }
}
