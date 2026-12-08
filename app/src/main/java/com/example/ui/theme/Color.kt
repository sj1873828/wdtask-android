package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Primary Brand Colors (Todoist inspired)
val PrimaryRed = Color(0xFFDB4C3F)
val PrimaryRedDark = Color(0xFFE44232)
val PrimaryRedHover = Color(0xFFC53727)

// Priorities
val PriorityA = Color(0xFFD1453B) // High / P1
val PriorityB = Color(0xFFEB8909) // Medium / P2
val PriorityC = Color(0xFF246FE0) // Low / P3
val PriorityNone = Color(0xFF808080) // P4 / None

// Accents & Contexts
val ContextPurple = Color(0xFF692FC2)
val SuccessGreen = Color(0xFF058527)
val WarningOrange = Color(0xFFF5A623)
val LinkBlue = Color(0xFF38BDF8)
val LinkBlueDark = Color(0xFF38BDF8)
val LinkBlueLight = Color(0xFF1967D2)

// Light Theme Palette
val LightBackground = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFFCFAF8)
val LightSurfaceVariant = Color(0xFFF1ECE8)
val LightBorder = Color(0xFFE8E5E1)
val LightTextPrimary = Color(0xFF202020)
val LightTextMuted = Color(0xFF808080)
val LightActiveItemBg = Color(0xFFFFEFE5)
val LightActiveItemText = Color(0xFFD1453B)

// Dark Theme Palette
val DarkBackground = Color(0xFF1E1E1E)
val DarkSurface = Color(0xFF282828)
val DarkSurfaceVariant = Color(0xFF333333)
val DarkBorder = Color(0xFF3F3F3F)
val DarkTextPrimary = Color(0xFFEEEEEE)
val DarkTextMuted = Color(0xFFAAAAAA)
val DarkActiveItemBg = Color(0xFF3D2E2B)
val DarkActiveItemText = Color(0xFFE44232)

// Task Card & Dashboard Palette
val TaskCardLight = Color(0xFFF5F3F0)
val TaskCardDark = Color(0xFF2A2A2A)

val DashPurpleBgLight = Color(0xFFEEEBFC)
val DashPurpleBgDark = Color(0xFF2D2842)
val DashPurpleAccent = Color(0xFF6E56CF)

val DashOrangeBgLight = Color(0xFFFDF0E8)
val DashOrangeBgDark = Color(0xFF3D2B22)
val DashOrangeAccent = Color(0xFFF97316)

val DashBlueBgLight = Color(0xFFE7F5FE)
val DashBlueBgDark = Color(0xFF1F3342)
val DashBlueAccent = Color(0xFF0EA5E9)

val DashGreenBgLight = Color(0xFFEAF7EE)
val DashGreenBgDark = Color(0xFF1F3828)
val DashGreenAccent = Color(0xFF22C55E)

// Project / Tag Palette
val TagColors = listOf(
    Color(0xFFB8256F),
    Color(0xFFDB4035),
    Color(0xFFFF9933),
    Color(0xFFFAD000),
    Color(0xFFAFB83B),
    Color(0xFF7ECC49),
    Color(0xFF299438),
    Color(0xFF6ACCBC),
    Color(0xFF158FAD),
    Color(0xFF14AAF5),
    Color(0xFF96C3EB),
    Color(0xFF4073FF),
    Color(0xFF884DFF)
)

fun getTagColor(name: String): Color {
    var hash = 0
    for (ch in name) {
        hash = ch.code + ((hash shl 5) - hash)
    }
    val index = kotlin.math.abs(hash) % TagColors.size
    return TagColors[index]
}
