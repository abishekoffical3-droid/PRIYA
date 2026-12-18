package com.example.ui.components

import androidx.compose.ui.graphics.Color

/**
 * 10 Visual styles for the J.A.R.V.I.S. / Priya AI Core Animation on Home Screen.
 * Includes Quantum Arc, Supernova, Anime Gamer Neko, Cyber Arc, Solar, Matrix, etc.
 */
enum class PriyaCoreStyle(
    val id: String,
    val title: String,
    val nepaliTitle: String,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val emoji: String
) {
    GREEN_QUANTUM_ORB(
        id = "green_quantum",
        title = "Quantum Arc Loop",
        nepaliTitle = "Green Quantum Orb (Atomic Loop)",
        primaryColorHex = 0xFF00FF66,
        secondaryColorHex = 0xFF00E5FF,
        emoji = "🟢"
    ),
    RED_SUPERNOVA_CORE(
        id = "red_supernova",
        title = "Supernova Vortex",
        nepaliTitle = "Red Supernova Core (Crimson Vortex)",
        primaryColorHex = 0xFFFF1744,
        secondaryColorHex = 0xFFFF5252,
        emoji = "🔴"
    ),
    PINK_GAMER_NEKO_ORB(
        id = "pink_gamer_neko",
        title = "Anime Gamer Neko",
        nepaliTitle = "Pink Anime Gamer Orb (Kawaii Neko)",
        primaryColorHex = 0xFFFF4081,
        secondaryColorHex = 0xFFFF80AB,
        emoji = "🌸"
    ),
    CYAN_ARC_REACTOR(
        id = "cyan_arc_reactor",
        title = "Electric Arc Reactor",
        nepaliTitle = "Cyan Arc Reactor (Iron Man Blue)",
        primaryColorHex = 0xFF00E5FF,
        secondaryColorHex = 0xFF0091EA,
        emoji = "⚡"
    ),
    DEEP_SPACE_NEBULA(
        id = "deep_space_nebula",
        title = "Deep Space Nebula",
        nepaliTitle = "Deep Space Nebula (Cosmic Purple)",
        primaryColorHex = 0xFF9C27B0,
        secondaryColorHex = 0xFFE040FB,
        emoji = "🌌"
    ),
    GOLDEN_CYBER_SUN(
        id = "golden_cyber_sun",
        title = "Solar Cyber Core",
        nepaliTitle = "Golden Solar Reactor (Solar Sun)",
        primaryColorHex = 0xFFFFD700,
        secondaryColorHex = 0xFFFF9100,
        emoji = "☀️"
    ),
    RAINBOW_CHAKRA_VORTEX(
        id = "rainbow_chakra",
        title = "Prism Chakra Vortex",
        nepaliTitle = "Rainbow Chakra Vortex (Prism Spectrum)",
        primaryColorHex = 0xFF00E676,
        secondaryColorHex = 0xFFFF1744,
        emoji = "🌈"
    ),
    MATRIX_CODE_RING(
        id = "matrix_code_ring",
        title = "Matrix Emerald Ring",
        nepaliTitle = "Matrix Code Ring (Hacker Green)",
        primaryColorHex = 0xFF00E676,
        secondaryColorHex = 0xFF76FF03,
        emoji = "💻"
    ),
    BLOOD_MOON_CRIMSON(
        id = "blood_moon",
        title = "Blood Moon Eclipse",
        nepaliTitle = "Blood Moon Eclipse (Blood Moon)",
        primaryColorHex = 0xFFD50000,
        secondaryColorHex = 0xFFFF6D00,
        emoji = "🩸"
    ),
    GLITCH_HOLOGRAM_DIAMOND(
        id = "glitch_hologram",
        title = "Glitch Hologram Diamond",
        nepaliTitle = "Glitch Hologram Diamond (Cyber Gem)",
        primaryColorHex = 0xFF651FFF,
        secondaryColorHex = 0xFF00E5FF,
        emoji = "💎"
    );

    val primaryColor: Color get() = Color(primaryColorHex)
    val secondaryColor: Color get() = Color(secondaryColorHex)

    companion object {
        fun fromId(id: String?): PriyaCoreStyle {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GREEN_QUANTUM_ORB
        }
    }
}
