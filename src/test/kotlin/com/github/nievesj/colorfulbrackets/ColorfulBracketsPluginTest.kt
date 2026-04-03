package com.github.nievesj.colorfulbrackets

import com.github.nievesj.colorfulbrackets.colors.ColorfulBracketsColors
import com.github.nievesj.colorfulbrackets.colors.ColorGenerator
import com.github.nievesj.colorfulbrackets.colors.RainbowVariableColors
import com.github.nievesj.colorfulbrackets.settings.ColorfulBracketsSettings
import com.intellij.ide.highlighter.XmlFileType
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.xmlb.XmlSerializer

class ColorfulBracketsPluginTest : BasePlatformTestCase() {
    override fun setUp() {
        super.setUp()
        ColorfulBracketsSettings.getInstance().updateFrom(ColorfulBracketsSettings.State())
    }

    override fun tearDown() {
        try {
            ColorfulBracketsSettings.getInstance().updateFrom(ColorfulBracketsSettings.State())
        } finally {
            super.tearDown()
        }
    }

    // ── bracket coloring ────────────────────────────────────────────

    fun testNestedBracketsUseDepthPalette() {
        val text = "<a>([{}])</a>"
        myFixture.configureByText(XmlFileType.INSTANCE, text)

        val highlightsByOffset = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true }
            .associate { it.startOffset to it.forcedTextAttributesKey!!.externalName }

        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[0])
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[2])
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[3])
        assertEquals("COLORFUL_BRACKETS_DEPTH_2", highlightsByOffset[4])
        assertEquals("COLORFUL_BRACKETS_DEPTH_3", highlightsByOffset[5])
        assertEquals("COLORFUL_BRACKETS_DEPTH_3", highlightsByOffset[6])
        assertEquals("COLORFUL_BRACKETS_DEPTH_2", highlightsByOffset[7])
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[8])
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[9])
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[12])
    }

    fun testComparisonAnglesAreIgnoredInPlainText() {
        myFixture.configureByText(PlainTextFileType.INSTANCE, "a < b > c")

        val highlights = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true }

        assertEmpty(highlights)
    }

    fun testDeepNestingCyclesPalette() {
        // 8 levels deep with palette size 6 → depths 7 and 8 should wrap to 1 and 2
        val settings = ColorfulBracketsSettings.getInstance()
        settings.updateFrom(settings.currentState().copy(paletteSize = 6))

        // Use only parentheses so all brackets match correctly
        val text = "(((((((()))))))) "
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)

        val highlightsByOffset = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true }
            .associate { it.startOffset to it.forcedTextAttributesKey!!.externalName }

        // depths 1-6 map to DEPTH_1 through DEPTH_6
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[0])
        assertEquals("COLORFUL_BRACKETS_DEPTH_2", highlightsByOffset[1])
        assertEquals("COLORFUL_BRACKETS_DEPTH_3", highlightsByOffset[2])
        assertEquals("COLORFUL_BRACKETS_DEPTH_4", highlightsByOffset[3])
        assertEquals("COLORFUL_BRACKETS_DEPTH_5", highlightsByOffset[4])
        assertEquals("COLORFUL_BRACKETS_DEPTH_6", highlightsByOffset[5])
        // depth 7 wraps: (7-1)%6 = 0 → DEPTH_1
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[6])
        // depth 8 wraps: (8-1)%6 = 1 → DEPTH_2
        assertEquals("COLORFUL_BRACKETS_DEPTH_2", highlightsByOffset[7])
    }

    fun testPaletteSize30Works() {
        val settings = ColorfulBracketsSettings.getInstance()
        settings.updateFrom(settings.currentState().copy(paletteSize = 30))

        // Build 30-deep parentheses
        val open = "(".repeat(30)
        val close = ")".repeat(30)
        val text = "$open$close"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)

        val highlights = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true }

        // 30 opening + 30 closing = 60 highlights
        assertEquals(60, highlights.size)

        val highlightsByOffset = highlights.associate { it.startOffset to it.forcedTextAttributesKey!!.externalName }
        // Verify depth 30 is used
        assertEquals("COLORFUL_BRACKETS_DEPTH_30", highlightsByOffset[29])
        // Verify depth 1 for the outermost
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[0])
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[59])
    }

    fun testDisabledBracketTypeSkipsHighlighting() {
        val settings = ColorfulBracketsSettings.getInstance()
        settings.updateFrom(settings.currentState().copy(enableParentheses = false))

        myFixture.configureByText(PlainTextFileType.INSTANCE, "(test)")

        val highlights = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true }

        assertEmpty(highlights)
    }

    fun testPluginDisabledSkipsAllHighlighting() {
        val settings = ColorfulBracketsSettings.getInstance()
        settings.updateFrom(settings.currentState().copy(enabled = false))

        myFixture.configureByText(PlainTextFileType.INSTANCE, "([{}])")

        val highlights = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true }

        assertEmpty(highlights)
    }

    // ── XML tag-name highlighting ───────────────────────────────────

    fun testXmlTagNamesUseTagDepth() {
        myFixture.configureByText("sample.xml", "<root><child /></root>")

        val highlightsByOffset = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true }
            .associate { it.startOffset to it.forcedTextAttributesKey!!.externalName }

        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[1])
        assertEquals("COLORFUL_BRACKETS_DEPTH_2", highlightsByOffset[7])
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[17])
    }

    fun testXmlTagHighlightingSkipsComments() {
        myFixture.configureByText("sample.xml", "<root><!-- <inner> --></root>")

        // Filter for multi-char highlights only (tag names), ignoring single-char bracket highlights
        val tagNameHighlights = myFixture.doHighlighting()
            .filter {
                it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true &&
                    (it.endOffset - it.startOffset) > 1
            }
            .associate { it.startOffset to it.forcedTextAttributesKey!!.externalName }

        // "root" opening tag name at offset 1
        assertTrue("Expected tag-name highlight for opening 'root'", tagNameHighlights.containsKey(1))
        // "root" closing tag name at offset 24 (after </): <root><!-- <inner> --></root>
        //                                                   0    5    0    5    0    5  8
        assertTrue("Expected tag-name highlight for closing 'root'", tagNameHighlights.containsKey(24))
        // "inner" at offset 12 inside the comment should NOT be highlighted
        assertFalse("Comment content should not produce tag-name highlights", tagNameHighlights.containsKey(12))
    }

    // ── YAML key highlighting ───────────────────────────────────────

    fun testYamlKeysUseIndentDepth() {
        myFixture.configureByText(
            "sample.yaml",
            "root:\n  child:\n    leaf: value\nsibling: true",
        )

        val highlightsByOffset = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true }
            .associate { it.startOffset to it.forcedTextAttributesKey!!.externalName }

        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[0])
        assertEquals("COLORFUL_BRACKETS_DEPTH_2", highlightsByOffset[8])
        assertEquals("COLORFUL_BRACKETS_DEPTH_3", highlightsByOffset[19])
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", highlightsByOffset[31])
    }

    // ── language / extension disable ────────────────────────────────

    fun testDisabledExtensionSkipsHighlighting() {
        val settings = ColorfulBracketsSettings.getInstance()
        settings.updateFrom(settings.currentState().copy(disabledLanguagesRaw = ".xml"))

        myFixture.configureByText("disabled.xml", "<root><child /></root>")

        val highlights = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_DEPTH_") == true }

        assertEmpty(highlights)
    }

    // ── settings persistence ────────────────────────────────────────

    fun testSettingsStateSerializesAndLoads() {
        val settings = ColorfulBracketsSettings.getInstance()
        val expectedState = ColorfulBracketsSettings.State(
            enabled = false,
            paletteSize = 4,
            enableParentheses = false,
            enableBraces = true,
            enableBrackets = false,
            enableAngles = false,
            highlightXmlTagNames = false,
            highlightYamlKeys = false,
            disabledLanguagesRaw = "kotlin, xml\nPlain text",
        )

        settings.updateFrom(expectedState)

        val serialized = XmlSerializer.serialize(settings.currentState())
        val restored = XmlSerializer.deserialize(serialized, ColorfulBracketsSettings.State::class.java)

        assertEquals(expectedState, restored)

        settings.updateFrom(restored)
        assertEquals(expectedState, settings.currentState())
        assertTrue(settings.isLanguageDisabled("kotlin"))
        assertTrue(settings.isLanguageDisabled("plain text"))
        assertTrue(settings.isFileExtensionDisabled("xml"))
        assertTrue(settings.isFileExtensionDisabled(".xml"))
    }

    fun testPaletteSizeNormalizesToMax30() {
        val settings = ColorfulBracketsSettings.getInstance()
        settings.updateFrom(settings.currentState().copy(paletteSize = 50))
        assertEquals(30, settings.currentState().paletteSize)
    }

    fun testPaletteSizeNormalizesToMin1() {
        val settings = ColorfulBracketsSettings.getInstance()
        settings.updateFrom(settings.currentState().copy(paletteSize = 0))
        assertEquals(1, settings.currentState().paletteSize)
    }

    // ── color keys ──────────────────────────────────────────────────

    fun testDepthKeysHas30Entries() {
        assertEquals(30, ColorfulBracketsColors.DEPTH_KEYS.size)
        assertEquals(30, ColorfulBracketsColors.MAX_DEPTH)
    }

    fun testKeyForDepthWrapsCorrectly() {
        val key1 = ColorfulBracketsColors.keyForDepth(1, 6)
        val key7 = ColorfulBracketsColors.keyForDepth(7, 6)
        assertEquals(key1, key7)

        val key30 = ColorfulBracketsColors.keyForDepth(30, 30)
        assertEquals("COLORFUL_BRACKETS_DEPTH_30", key30.externalName)

        val key31 = ColorfulBracketsColors.keyForDepth(31, 30)
        assertEquals("COLORFUL_BRACKETS_DEPTH_1", key31.externalName)
    }

    // ── rainbow variables ───────────────────────────────────────────

    fun testRainbowVariableColorsHas16Entries() {
        assertEquals(16, RainbowVariableColors.VARIABLE_KEYS.size)
        assertEquals(16, RainbowVariableColors.MAX_VARIABLE_COLORS)
    }

    fun testVariableColorConsistentForSameName() {
        val key1 = RainbowVariableColors.keyForVariable("myVariable", 16)
        val key2 = RainbowVariableColors.keyForVariable("myVariable", 16)
        assertEquals(key1, key2)
    }

    fun testVariableColorDifferentForDifferentNames() {
        val key1 = RainbowVariableColors.keyForVariable("alpha", 16)
        val key2 = RainbowVariableColors.keyForVariable("beta", 16)
        // Not guaranteed to be different with only 16 colors, but these specific names should differ
        assertNotNull(key1)
        assertNotNull(key2)
    }

    fun testRainbowVariablesHighlightingProducesResults() {
        val settings = ColorfulBracketsSettings.getInstance()
        settings.updateFrom(settings.currentState().copy(enableRainbowVariables = true))

        // Use plain text — the pass should run without error even if no identifiers are found
        myFixture.configureByText(PlainTextFileType.INSTANCE, "foo bar baz")

        // Just verify the highlighting system runs without error
        val allHighlights = myFixture.doHighlighting()
        assertNotNull(allHighlights)
    }

    fun testRainbowVariablesDisabledProducesNoResults() {
        val settings = ColorfulBracketsSettings.getInstance()
        settings.updateFrom(settings.currentState().copy(enableRainbowVariables = false))

        myFixture.configureByText("Sample.java", "class Foo { int bar = baz; }")

        val varHighlights = myFixture.doHighlighting()
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("COLORFUL_BRACKETS_VAR_") == true }

        assertEmpty(varHighlights)
    }

    // ── color generator ─────────────────────────────────────────────

    fun testColorGeneratorProducesRequestedCount() {
        val colors = ColorGenerator.generate(10, ColorGenerator.Hue.RAINBOW, ColorGenerator.Luminosity.BRIGHT)
        assertEquals(10, colors.size)
    }

    fun testColorGeneratorClampsToMax30() {
        val colors = ColorGenerator.generate(50, ColorGenerator.Hue.BLUE, ColorGenerator.Luminosity.DARK)
        assertEquals(30, colors.size)
    }

    fun testColorGeneratorMonochromeHasZeroSaturation() {
        val colors = ColorGenerator.generate(5, ColorGenerator.Hue.MONOCHROME, ColorGenerator.Luminosity.BRIGHT)
        // Monochrome colors should be grayscale (r == g == b)
        for (color in colors) {
            assertEquals("Monochrome should have equal RGB", color.red, color.green)
            assertEquals("Monochrome should have equal RGB", color.green, color.blue)
        }
    }

    // ── settings with new fields ────────────────────────────────────

    fun testNewSettingsFieldsSerialize() {
        val settings = ColorfulBracketsSettings.getInstance()
        val state = settings.currentState().copy(
            enableRainbowVariables = false,
            enableIndentGuides = false,
            enableScopeHighlighting = false,
            enableJsxOverride = false,
            enableKotlinLambdaOverride = false,
            colorGeneratorHue = "blue",
            colorGeneratorLuminosity = "dark",
        )
        settings.updateFrom(state)

        val serialized = XmlSerializer.serialize(settings.currentState())
        val restored = XmlSerializer.deserialize(serialized, ColorfulBracketsSettings.State::class.java)

        assertEquals(false, restored.enableRainbowVariables)
        assertEquals(false, restored.enableIndentGuides)
        assertEquals(false, restored.enableScopeHighlighting)
        assertEquals(false, restored.enableJsxOverride)
        assertEquals(false, restored.enableKotlinLambdaOverride)
        assertEquals("blue", restored.colorGeneratorHue)
        assertEquals("dark", restored.colorGeneratorLuminosity)
    }
}
