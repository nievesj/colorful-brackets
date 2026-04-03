package com.github.nievesj.colorfulbrackets.colors

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.PlainSyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import javax.swing.Icon

class ColorfulBracketsColorSettingsPage : ColorSettingsPage {
    override fun getDisplayName(): String = "Colorful Brackets"

    override fun getIcon(): Icon? = null

    override fun getHighlighter(): SyntaxHighlighter = PlainSyntaxHighlighter()

    override fun getDemoText(): String = buildString {
        // Bracket depths 1-10
        append("// Bracket depth colors\n")
        for (i in 1..10) append("<depth$i>(</depth$i>")
        append("···")
        for (i in 10 downTo 1) append("<depth$i>)</depth$i>")
        append("\n\n// Rainbow variable colors\n")
        // Variable colors
        for (i in 1..RainbowVariableColors.MAX_VARIABLE_COLORS) {
            append("<var$i>var$i</var$i> ")
        }
    }

    override fun getAdditionalHighlightingTagToDescriptorMap(): Map<String, TextAttributesKey> {
        val map = mutableMapOf<String, TextAttributesKey>()
        ColorfulBracketsColors.DEPTH_KEYS.forEachIndexed { i, key -> map["depth${i + 1}"] = key }
        RainbowVariableColors.VARIABLE_KEYS.forEachIndexed { i, key -> map["var${i + 1}"] = key }
        return map
    }

    override fun getAttributeDescriptors(): Array<AttributesDescriptor> {
        val descs = mutableListOf<AttributesDescriptor>()
        ColorfulBracketsColors.DEPTH_KEYS.forEachIndexed { i, key ->
            descs += AttributesDescriptor("Bracket depth ${i + 1}", key)
        }
        RainbowVariableColors.VARIABLE_KEYS.forEachIndexed { i, key ->
            descs += AttributesDescriptor("Rainbow variable ${i + 1}", key)
        }
        return descs.toTypedArray()
    }

    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY
}
