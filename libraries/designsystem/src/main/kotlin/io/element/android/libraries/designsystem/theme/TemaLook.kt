/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.designsystem.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.element.android.compound.tokens.generated.SemanticColors

/** One accent color of TEMA: the strong color and the dark color of own message bubbles. */
data class TemaAccent(val name: String, val strong: Color?, val bubble: Color?, val subtle: Color?)

/** A glow color for highlighted messages. */
data class TemaHighlightColor(val name: String, val color: Color)

/** How bright the glow of a highlighted message is: 1 is the default. */
data class TemaGlow(val name: String, val strength: Float)

/** A chat wallpaper: null colors mean the plain background. */
data class TemaWallpaper(val name: String, val colors: List<Color>?)

/**
 * TEMA look chosen by the user: accent color and chat wallpaper.
 * Kept in snapshot state, so every screen updates as soon as it changes.
 */
object TemaLook {
    private const val PREFS = "tema_look"
    private const val KEY_ACCENT = "accent_v3"
    private const val KEY_WALLPAPER = "wallpaper_v2"
    private const val KEY_HIGHLIGHT = "highlight_v1"
    private const val KEY_GLOW = "glow_v1"

    val accents = listOf(
        TemaAccent("Фиолетовый", Color(0xFF8B5CF6), Color(0xFF6D3FE0), Color(0xFF231A3D)),
        TemaAccent("Синий", Color(0xFF60A5FA), Color(0xFF1E3A6E), Color(0xFF15233D)),
        TemaAccent("Оранжевый", Color(0xFFFB923C), Color(0xFF6E3410), Color(0xFF3A2112)),
        TemaAccent("Розовый", Color(0xFFF472B6), Color(0xFF6E1F48), Color(0xFF3A1729)),
        TemaAccent("Бирюзовый", Color(0xFF2DD4BF), Color(0xFF0F5A52), Color(0xFF0F2E2B)),
    )

    val wallpapers = listOf(
        TemaWallpaper("Без обоев", null),
        TemaWallpaper("TEMA", listOf(Color(0xFF1A1426), Color(0xFF14141C), Color(0xFF0B0B10))),
        TemaWallpaper("Ночь", listOf(Color(0xFF0B0D14), Color(0xFF1B1F3A))),
        TemaWallpaper("Закат", listOf(Color(0xFF1A0F1F), Color(0xFF3A1A2A), Color(0xFF4A2A1A))),
        TemaWallpaper("Океан", listOf(Color(0xFF061A24), Color(0xFF0B2E3D))),
        TemaWallpaper("Лес", listOf(Color(0xFF0B140D), Color(0xFF16301C))),
        TemaWallpaper("Аврора", listOf(Color(0xFF0B0D14), Color(0xFF17304A), Color(0xFF2A1A4A))),
    )

    /** Glow colors of highlighted messages, as in the prototype. Only this phone sees the choice. */
    val highlightColors = listOf(
        TemaHighlightColor("Оранжевый", Color(0xFFFF8A1E)),
        TemaHighlightColor("Жёлтый", Color(0xFFFACC15)),
        TemaHighlightColor("Красный", Color(0xFFEF4444)),
        TemaHighlightColor("Розовый", Color(0xFFF472B6)),
        TemaHighlightColor("Фиолетовый", Color(0xFFA78BFA)),
        TemaHighlightColor("Голубой", Color(0xFF38BDF8)),
        TemaHighlightColor("Зелёный", Color(0xFF4ADE80)),
        TemaHighlightColor("Белый", Color(0xFFFFFFFF)),
    )

    val glows = listOf(
        TemaGlow("Слабая", 0.55f),
        TemaGlow("Средняя", 1f),
        TemaGlow("Сильная", 1.5f),
    )

    var highlightIndex by mutableIntStateOf(0)
        private set
    var glowIndex by mutableIntStateOf(1)
        private set

    var accentIndex by mutableIntStateOf(0)
        private set
    var wallpaperIndex by mutableIntStateOf(1)
        private set

    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Purple and the TEMA wallpaper are the defaults, like in the prototype. The olive «lime» accent is gone:
        // the key changed so every phone starts again from purple.
        accentIndex = prefs.getInt(KEY_ACCENT, 0).coerceIn(accents.indices)
        wallpaperIndex = prefs.getInt(KEY_WALLPAPER, 1).coerceIn(wallpapers.indices)
        highlightIndex = prefs.getInt(KEY_HIGHLIGHT, 0).coerceIn(highlightColors.indices)
        glowIndex = prefs.getInt(KEY_GLOW, 1).coerceIn(glows.indices)
    }

    fun setHighlight(context: Context, index: Int) {
        highlightIndex = index.coerceIn(highlightColors.indices)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_HIGHLIGHT, highlightIndex).apply()
    }

    fun setGlow(context: Context, index: Int) {
        glowIndex = index.coerceIn(glows.indices)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_GLOW, glowIndex).apply()
    }

    /** The glow color of highlighted messages chosen on this phone. */
    val highlight: Color get() = highlightColors[highlightIndex].color

    /** The glow strength chosen on this phone. */
    val glowStrength: Float get() = glows[glowIndex].strength

    fun setAccent(context: Context, index: Int) {
        accentIndex = index.coerceIn(accents.indices)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_ACCENT, accentIndex).apply()
    }

    fun setWallpaper(context: Context, index: Int) {
        wallpaperIndex = index.coerceIn(wallpapers.indices)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_WALLPAPER, wallpaperIndex).apply()
    }

    val accent: TemaAccent get() = accents[accentIndex]

    /** Bubbles of the other people: a neutral graphite, as in the prototype. */
    val otherBubble: Color get() = if (accent.strong == null) Color(0xFF23232F) else Color(0xFF23232F)

    fun wallpaperBrush(): Brush? = wallpapers[wallpaperIndex].colors?.let { Brush.verticalGradient(it) }

    /** Applies the chosen accent to the dark palette. */
    fun applyTo(colors: SemanticColors): SemanticColors {
        val a = accent
        val strong = a.strong ?: return colors
        val subtle = a.subtle ?: colors.bgAccentSubtle
        return colors.copy(
            bgAccentRest = strong,
            bgAccentHovered = strong,
            bgAccentPressed = strong,
            bgAccentSubtle = subtle,
            bgActionPrimaryRest = strong,
            bgActionPrimaryHovered = strong,
            bgActionPrimaryPressed = strong.copy(alpha = 0.8f),
            bgBadgeAccent = strong,
            borderAccentPrimary = strong,
            borderAccentSubtle = strong.copy(alpha = 0.6f),
            iconAccentPrimary = strong,
            iconAccentTertiary = strong,
            textActionAccent = strong,
            gradientActionStop1 = strong,
            gradientActionStop2 = strong,
            gradientActionStop3 = strong.copy(alpha = 0.8f),
            gradientActionStop4 = strong.copy(alpha = 0.6f),
        )
    }
}
