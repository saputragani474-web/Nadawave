package com.nadawave.app.audio

enum class EqPreset(val label: String, val gainsDb: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass Boost", listOf(6f, 4f, 1f, 0f, 0f)),
    TREBLE_BOOST("Treble Boost", listOf(0f, 0f, 1f, 4f, 6f)),
    VOCAL("Vocal", listOf(-2f, 1f, 4f, 3f, 1f)),
    ROCK("Rock", listOf(4f, 2f, -1f, 2f, 4f)),
    POP("Pop", listOf(2f, 3f, 2f, 1f, 2f)),
    JAZZ("Jazz", listOf(3f, 1f, 0f, 2f, 3f)),
    CLASSICAL("Classical", listOf(3f, 2f, 0f, 2f, 4f)),
    ELECTRONIC("Electronic", listOf(5f, 3f, 0f, 2f, 4f)),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f))
}
