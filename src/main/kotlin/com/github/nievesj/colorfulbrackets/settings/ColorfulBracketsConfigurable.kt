package com.github.nievesj.colorfulbrackets.settings

import com.github.nievesj.colorfulbrackets.colors.ColorfulBracketsColors
import com.github.nievesj.colorfulbrackets.colors.ColorGenerator
import com.intellij.openapi.components.service
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.ProjectManager
import java.awt.BorderLayout
import java.awt.FlowLayout
import javax.swing.*

class ColorfulBracketsConfigurable : SearchableConfigurable {
    private var ui: Ui? = null

    override fun getId(): String = "com.github.nievesj.colorfulbrackets.settings"

    override fun getDisplayName(): String = "Colorful Brackets"

    override fun createComponent(): JComponent {
        val currentUi = ui ?: Ui().also {
            ui = it
            it.reset(ColorfulBracketsSettings.getInstance().currentState())
        }
        return currentUi.panel
    }

    override fun getPreferredFocusedComponent(): JComponent? = ui?.enabledCheckBox

    override fun isModified(): Boolean {
        val currentUi = ui ?: return false
        return currentUi.toState() != ColorfulBracketsSettings.getInstance().currentState()
    }

    override fun apply() {
        val currentUi = ui ?: return
        val settings = ColorfulBracketsSettings.getInstance()
        val newState = currentUi.toState()
        if (newState == settings.currentState()) return

        settings.updateFrom(newState)
        ProjectManager.getInstance().openProjects.forEach { project ->
            project.service<com.github.nievesj.colorfulbrackets.highlighting.ColorfulBracketsProjectService>()
                .restartHighlighting()
        }
    }

    override fun reset() {
        ui?.reset(ColorfulBracketsSettings.getInstance().currentState())
    }

    override fun disposeUIResources() {
        ui = null
    }

    private class Ui {
        val enabledCheckBox = JCheckBox("Enable colorful bracket highlighting")
        private val paletteSpinner = JSpinner(
            SpinnerNumberModel(ColorfulBracketsSettings.DEFAULT_PALETTE_SIZE, 1, ColorfulBracketsColors.MAX_DEPTH, 1),
        )
        private val parenthesesCheckBox = JCheckBox("Highlight parentheses ()")
        private val bracesCheckBox = JCheckBox("Highlight braces {}")
        private val bracketsCheckBox = JCheckBox("Highlight brackets []")
        private val anglesCheckBox = JCheckBox("Highlight angle brackets <>")
        private val xmlTagNamesCheckBox = JCheckBox("Highlight XML/HTML tag names")
        private val yamlKeysCheckBox = JCheckBox("Highlight YAML keys")
        // Rainbow variables
        private val rainbowVarsCheckBox = JCheckBox("Rainbow variable coloring")
        // Indent guides
        private val indentGuidesCheckBox = JCheckBox("Colorful indent guides")
        // Scope highlighting
        private val scopeCheckBox = JCheckBox("Scope highlighting (Ctrl+RightClick / Alt+RightClick)")
        // Language adapters
        private val jsxOverrideCheckBox = JCheckBox("Override JSX HTML_CODE colors")
        private val kotlinLambdaCheckBox = JCheckBox("Override Kotlin lambda brace colors")
        // Color generator
        private val hueCombo = JComboBox(ColorGenerator.Hue.entries.map { it.label }.toTypedArray())
        private val luminosityCombo = JComboBox(ColorGenerator.Luminosity.entries.map { it.label }.toTypedArray())
        // Disabled languages
        private val disabledLanguagesArea = JTextArea(3, 32)

        val panel: JPanel = createPanel()

        fun reset(state: ColorfulBracketsSettings.State) {
            enabledCheckBox.isSelected = state.enabled
            paletteSpinner.value = state.paletteSize
            parenthesesCheckBox.isSelected = state.enableParentheses
            bracesCheckBox.isSelected = state.enableBraces
            bracketsCheckBox.isSelected = state.enableBrackets
            anglesCheckBox.isSelected = state.enableAngles
            xmlTagNamesCheckBox.isSelected = state.highlightXmlTagNames
            yamlKeysCheckBox.isSelected = state.highlightYamlKeys
            rainbowVarsCheckBox.isSelected = state.enableRainbowVariables
            indentGuidesCheckBox.isSelected = state.enableIndentGuides
            scopeCheckBox.isSelected = state.enableScopeHighlighting
            jsxOverrideCheckBox.isSelected = state.enableJsxOverride
            kotlinLambdaCheckBox.isSelected = state.enableKotlinLambdaOverride
            hueCombo.selectedItem = ColorGenerator.Hue.entries.find { it.name.equals(state.colorGeneratorHue, true) }?.label ?: "Rainbow"
            luminosityCombo.selectedItem = ColorGenerator.Luminosity.entries.find { it.name.equals(state.colorGeneratorLuminosity, true) }?.label ?: "Bright"
            disabledLanguagesArea.text = state.disabledLanguagesRaw
        }

        fun toState(): ColorfulBracketsSettings.State =
            ColorfulBracketsSettings.State(
                enabled = enabledCheckBox.isSelected,
                paletteSize = paletteSpinner.value as Int,
                enableParentheses = parenthesesCheckBox.isSelected,
                enableBraces = bracesCheckBox.isSelected,
                enableBrackets = bracketsCheckBox.isSelected,
                enableAngles = anglesCheckBox.isSelected,
                highlightXmlTagNames = xmlTagNamesCheckBox.isSelected,
                highlightYamlKeys = yamlKeysCheckBox.isSelected,
                disabledLanguagesRaw = disabledLanguagesArea.text,
                enableRainbowVariables = rainbowVarsCheckBox.isSelected,
                enableIndentGuides = indentGuidesCheckBox.isSelected,
                enableScopeHighlighting = scopeCheckBox.isSelected,
                enableJsxOverride = jsxOverrideCheckBox.isSelected,
                enableKotlinLambdaOverride = kotlinLambdaCheckBox.isSelected,
                colorGeneratorHue = ColorGenerator.Hue.entries.find { it.label == hueCombo.selectedItem }?.name?.lowercase() ?: "rainbow",
                colorGeneratorLuminosity = ColorGenerator.Luminosity.entries.find { it.label == luminosityCombo.selectedItem }?.name?.lowercase() ?: "bright",
            )

        private fun createPanel(): JPanel {
            val content = JPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                add(enabledCheckBox)
                add(Box.createVerticalStrut(8))
                add(labeledRow("Palette size:", paletteSpinner))
                add(Box.createVerticalStrut(8))
                // ── Bracket types
                add(sectionLabel("Bracket Types"))
                add(parenthesesCheckBox)
                add(bracesCheckBox)
                add(bracketsCheckBox)
                add(anglesCheckBox)
                add(Box.createVerticalStrut(8))
                // ── Language highlights
                add(sectionLabel("Language Highlights"))
                add(xmlTagNamesCheckBox)
                add(yamlKeysCheckBox)
                add(Box.createVerticalStrut(8))
                // ── Rainbow variables
                add(sectionLabel("Rainbow Variables"))
                add(rainbowVarsCheckBox)
                add(Box.createVerticalStrut(8))
                // ── Indent guides
                add(sectionLabel("Indent Guides"))
                add(indentGuidesCheckBox)
                add(Box.createVerticalStrut(8))
                // ── Scope highlighting
                add(sectionLabel("Scope Highlighting"))
                add(scopeCheckBox)
                add(Box.createVerticalStrut(8))
                // ── Language-specific overrides
                add(sectionLabel("Language Overrides"))
                add(jsxOverrideCheckBox)
                add(kotlinLambdaCheckBox)
                add(Box.createVerticalStrut(8))
                // ── Color generator
                add(sectionLabel("Color Generator Preferences"))
                add(labeledRow("Hue:", hueCombo))
                add(labeledRow("Luminosity:", luminosityCombo))
                add(Box.createVerticalStrut(12))
                // ── Disabled languages
                add(JLabel("Disabled languages/extensions (comma/semicolon/newline separated):"))
                add(Box.createVerticalStrut(4))
                add(JScrollPane(disabledLanguagesArea))
            }

            return JPanel(BorderLayout()).apply {
                border = com.intellij.util.ui.JBUI.Borders.empty(12)
                add(content, BorderLayout.NORTH)
            }
        }

        private fun sectionLabel(text: String): JComponent =
            JLabel(text).apply {
                font = font.deriveFont(java.awt.Font.BOLD)
                alignmentX = 0f
                border = BorderFactory.createEmptyBorder(4, 0, 2, 0)
            }

        private fun labeledRow(labelText: String, component: JComponent): JPanel =
            JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)).apply {
                add(JLabel(labelText))
                add(component)
                alignmentX = 0f
            }
    }
}
