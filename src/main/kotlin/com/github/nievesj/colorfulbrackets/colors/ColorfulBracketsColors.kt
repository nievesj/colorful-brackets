package com.github.nievesj.colorfulbrackets.colors

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.ui.JBColor
import java.awt.Color

object ColorfulBracketsColors {
    /** Maximum number of depth colors the plugin supports. */
    const val MAX_DEPTH: Int = 30

    /**
     * Creates a [JBColor] with a dark-theme default and a slightly darker light-theme variant.
     */
    private fun jb(dark: Int, light: Int): JBColor = JBColor(Color(light), Color(dark))

    @Suppress("deprecation")
    private fun createKey(name: String, color: JBColor): TextAttributesKey =
        TextAttributesKey.createTextAttributesKey(
            "COLORFUL_BRACKETS_$name",
            TextAttributes(color, null, null, null, 0),
        )

    /**
     * 30 depth-color keys.  The first 6 match the original One-Dark-inspired
     * palette so existing users keep their configuration.  Colors 7-30 are
     * chosen for maximum visual distinction across both light and dark themes.
     *
     * Each color has a dark-theme variant (saturated, bright) and a
     * light-theme variant (slightly darker / more saturated for readability).
     */
    val DEPTH_KEYS: List<TextAttributesKey> = listOf(
        // ── original 6 ──────────────────────────────────────────────
        createKey("DEPTH_1", jb(0xE06C75, 0xBE3A42)),   // red
        createKey("DEPTH_2", jb(0xE5C07B, 0xB58E3A)),   // yellow
        createKey("DEPTH_3", jb(0x98C379, 0x5E9A3E)),   // green
        createKey("DEPTH_4", jb(0x56B6C2, 0x2D8E98)),   // cyan
        createKey("DEPTH_5", jb(0x61AFEF, 0x2F7BBF)),   // blue
        createKey("DEPTH_6", jb(0xC678DD, 0x9B40B5)),   // purple
        // ── extended palette ────────────────────────────────────────
        createKey("DEPTH_7", jb(0xD19A66, 0xA96D33)),   // orange
        createKey("DEPTH_8", jb(0xE06C9F, 0xBB3A72)),   // pink
        createKey("DEPTH_9", jb(0x7EC8E3, 0x4599B5)),   // sky blue
        createKey("DEPTH_10", jb(0xA6CC70, 0x6E9A3C)),  // lime
        createKey("DEPTH_11", jb(0xDB8B6E, 0xB35D3B)),  // salmon
        createKey("DEPTH_12", jb(0x9CDCFE, 0x4AA6D1)),  // ice blue
        createKey("DEPTH_13", jb(0xDCDCAA, 0xA8A86E)),  // khaki
        createKey("DEPTH_14", jb(0xB58DAE, 0x8B5F82)),  // mauve
        createKey("DEPTH_15", jb(0x4EC9B0, 0x2A9B85)),  // teal
        createKey("DEPTH_16", jb(0xF4845F, 0xCC5530)),  // coral
        createKey("DEPTH_17", jb(0x7BD88F, 0x42AB5A)),  // mint
        createKey("DEPTH_18", jb(0xD4A0E0, 0xA868BA)),  // lavender
        createKey("DEPTH_19", jb(0xC8C864, 0x9A9A30)),  // olive
        createKey("DEPTH_20", jb(0xE88E5A, 0xC0602A)),  // tangerine
        createKey("DEPTH_21", jb(0x73C991, 0x3F9B63)),  // jade
        createKey("DEPTH_22", jb(0xCC8EC4, 0xA46098)),  // orchid
        createKey("DEPTH_23", jb(0x6FBECC, 0x3D909F)),  // cerulean
        createKey("DEPTH_24", jb(0xD9B263, 0xB08530)),  // gold
        createKey("DEPTH_25", jb(0xE87882, 0xC04550)),  // rose
        createKey("DEPTH_26", jb(0x8FBE6F, 0x5F903D)),  // fern
        createKey("DEPTH_27", jb(0x83A0D0, 0x5070A5)),  // steel blue
        createKey("DEPTH_28", jb(0xBC85A7, 0x93577B)),  // dusty rose
        createKey("DEPTH_29", jb(0xA5D6A7, 0x6BAA6E)),  // seafoam
        createKey("DEPTH_30", jb(0xCE93D8, 0xA565B0)),  // plum
    )

    /** Pre-computed array for O(1) indexed access — avoids list bounds checks in hot paths. */
    private val DEPTH_KEYS_ARRAY: Array<TextAttributesKey> = DEPTH_KEYS.toTypedArray()

    fun keyForDepth(depth: Int, paletteSize: Int): TextAttributesKey {
        val safePaletteSize = paletteSize.coerceIn(1, MAX_DEPTH)
        return DEPTH_KEYS_ARRAY[(depth - 1) % safePaletteSize]
    }
}
