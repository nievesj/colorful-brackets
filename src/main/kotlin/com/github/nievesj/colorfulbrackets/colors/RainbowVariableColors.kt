package com.github.nievesj.colorfulbrackets.colors

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.ui.JBColor
import java.awt.Color

object RainbowVariableColors {
    const val MAX_VARIABLE_COLORS: Int = 16

    private fun jb(dark: Int, light: Int): JBColor = JBColor(Color(light), Color(dark))

    @Suppress("deprecation")
    private fun createKey(name: String, color: JBColor): TextAttributesKey =
        TextAttributesKey.createTextAttributesKey(
            "COLORFUL_BRACKETS_$name",
            TextAttributes(color, null, null, null, 0),
        )

    val VARIABLE_KEYS: List<TextAttributesKey> = listOf(
        createKey("VAR_1", jb(0xE06C75, 0xBE3A42)),   // red
        createKey("VAR_2", jb(0x61AFEF, 0x2F7BBF)),   // blue
        createKey("VAR_3", jb(0x98C379, 0x5E9A3E)),   // green
        createKey("VAR_4", jb(0xD19A66, 0xA96D33)),   // orange
        createKey("VAR_5", jb(0xC678DD, 0x9B40B5)),   // purple
        createKey("VAR_6", jb(0x56B6C2, 0x2D8E98)),   // cyan
        createKey("VAR_7", jb(0xE5C07B, 0xB58E3A)),   // yellow
        createKey("VAR_8", jb(0xE06C9F, 0xBB3A72)),   // pink
        createKey("VAR_9", jb(0x4EC9B0, 0x2A9B85)),   // teal
        createKey("VAR_10", jb(0xF4845F, 0xCC5530)),   // coral
        createKey("VAR_11", jb(0x7BD88F, 0x42AB5A)),   // mint
        createKey("VAR_12", jb(0xD4A0E0, 0xA868BA)),   // lavender
        createKey("VAR_13", jb(0xD9B263, 0xB08530)),   // gold
        createKey("VAR_14", jb(0x83A0D0, 0x5070A5)),   // steel blue
        createKey("VAR_15", jb(0x8FBE6F, 0x5F903D)),   // fern
        createKey("VAR_16", jb(0xCC8EC4, 0xA46098)),   // orchid
    )

    private val VARIABLE_KEYS_ARRAY: Array<TextAttributesKey> = VARIABLE_KEYS.toTypedArray()

    fun keyForVariable(name: String, paletteSize: Int): TextAttributesKey {
        val safeSize = paletteSize.coerceIn(1, MAX_VARIABLE_COLORS)
        val hash = name.hashCode() and 0x7FFFFFFF
        return VARIABLE_KEYS_ARRAY[hash % safeSize]
    }
}

