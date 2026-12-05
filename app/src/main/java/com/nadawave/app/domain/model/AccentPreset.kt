package com.nadawave.app.domain.model

enum class AccentPreset(
    val displayName: String,
    val colorHex: Long
) {
    VIOLET("Ungu", 0xFF7C4DFF),
    BLUE("Biru", 0xFF448AFF),
    TEAL("Toska", 0xFF00BFA5),
    GREEN("Hijau", 0xFF00C853),
    ORANGE("Oranye", 0xFFFF9100),
    PINK("Merah Muda", 0xFFFF4081),
    RED("Merah", 0xFFFF5252),
    GOLD("Emas", 0xFFFFC400)
}
