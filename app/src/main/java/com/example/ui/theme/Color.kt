package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// PulseBeat Exact Color Palette
val PbCanvas = Color(0xFF121212)
val PbDeepChrome = Color(0xFF090909)
val PbElevatedCard = Color(0xFF181818)
val PbInteractiveSurface = Color(0xFF242424)
val PbSkeleton = Color(0xFF202020)
val PbCardBorder = Color(0x14FFFFFF) // rgba(255,255,255,0.08)

val PbEmerald = Color(0xFF1DB954)
val PbEmeraldActive = Color(0xFF1ED760)
val PbEmeraldSubtle = Color(0x261DB954) // rgba(29,185,84,0.15)

val PbTextPrimary = Color(0xFFFFFFFF)
val PbTextSecondary = Color(0xFFD4D4D4)
val PbTextMuted = Color(0xFFA3A3A3)
val PbTextDim = Color(0xFF737373)
val PbTextOnEmerald = Color(0xFF000000)

val PbOfflineAmber = Color(0xFFF59E0B)
val PbDestructiveRed = Color(0xFFF87171)

val PbFallbackStart = Color(0xFF282828)
val PbFallbackEnd = Color(0xFF161616)

// 7 User Avatar Colors
val PbAvatarColors = listOf(
    "#1DB954" to Color(0xFF1DB954),
    "#3B82F6" to Color(0xFF3B82F6),
    "#EC4899" to Color(0xFFEC4899),
    "#F59E0B" to Color(0xFFF59E0B),
    "#10B981" to Color(0xFF10B981),
    "#06B6D4" to Color(0xFF06B6D4),
    "#EF4444" to Color(0xFFEF4444)
)

fun parseAvatarColor(hex: String): Color {
    return PbAvatarColors.firstOrNull { it.first.equals(hex, ignoreCase = true) }?.second
        ?: PbEmerald
}

data class AmbientPalette(
    val name: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val accentSolid: Color
)

// 7 Deterministic Ambient Palettes
val PbAmbientPalettes = listOf(
    // 1. Emerald: rgba(29,185,84,0.34) -> rgba(16,88,46,0.14)
    AmbientPalette(
        name = "Emerald",
        primaryColor = Color(29, 185, 84, (0.34f * 255).toInt()),
        secondaryColor = Color(16, 88, 46, (0.14f * 255).toInt()),
        accentSolid = Color(0xFF1DB954)
    ),
    // 2. Blue: rgba(59,130,246,0.34) -> rgba(29,78,216,0.14)
    AmbientPalette(
        name = "Blue",
        primaryColor = Color(59, 130, 246, (0.34f * 255).toInt()),
        secondaryColor = Color(29, 78, 216, (0.14f * 255).toInt()),
        accentSolid = Color(0xFF3B82F6)
    ),
    // 3. Pink: rgba(236,72,153,0.32) -> rgba(157,23,77,0.14)
    AmbientPalette(
        name = "Pink",
        primaryColor = Color(236, 72, 153, (0.32f * 255).toInt()),
        secondaryColor = Color(157, 23, 77, (0.14f * 255).toInt()),
        accentSolid = Color(0xFFEC4899)
    ),
    // 4. Amber: rgba(245,158,11,0.32) -> rgba(180,83,9,0.14)
    AmbientPalette(
        name = "Amber",
        primaryColor = Color(245, 158, 11, (0.32f * 255).toInt()),
        secondaryColor = Color(180, 83, 9, (0.14f * 255).toInt()),
        accentSolid = Color(0xFFF59E0B)
    ),
    // 5. Teal: rgba(16,185,129,0.34) -> rgba(4,120,87,0.14)
    AmbientPalette(
        name = "Teal",
        primaryColor = Color(16, 185, 129, (0.34f * 255).toInt()),
        secondaryColor = Color(4, 120, 87, (0.14f * 255).toInt()),
        accentSolid = Color(0xFF10B981)
    ),
    // 6. Red: rgba(239,68,68,0.32) -> rgba(153,27,27,0.14)
    AmbientPalette(
        name = "Red",
        primaryColor = Color(239, 68, 68, (0.32f * 255).toInt()),
        secondaryColor = Color(153, 27, 27, (0.14f * 255).toInt()),
        accentSolid = Color(0xFFEF4444)
    ),
    // 7. Sky: rgba(14,165,233,0.34) -> rgba(3,105,161,0.14)
    AmbientPalette(
        name = "Sky",
        primaryColor = Color(14, 165, 233, (0.34f * 255).toInt()),
        secondaryColor = Color(3, 105, 161, (0.14f * 255).toInt()),
        accentSolid = Color(0xFF0EA5E9)
    )
)

fun computeAmbientPalette(trackId: String, trackTitle: String): AmbientPalette {
    val key = "$trackId-$trackTitle"
    var hash = 0u
    for (ch in key) {
        hash = hash * 31u + ch.code.toUInt()
    }
    val idx = (hash % PbAmbientPalettes.size.toUInt()).toInt()
    return PbAmbientPalettes[idx]
}
