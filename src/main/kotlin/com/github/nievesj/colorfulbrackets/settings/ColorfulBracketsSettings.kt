package com.github.nievesj.colorfulbrackets.settings

import com.github.nievesj.colorfulbrackets.colors.ColorfulBracketsColors
import com.intellij.openapi.components.SerializablePersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service

@Service(Service.Level.APP)
@State(name = "ColorfulBracketsSettings", storages = [Storage("ColorfulBracketsSettings.xml")])
class ColorfulBracketsSettings : SerializablePersistentStateComponent<ColorfulBracketsSettings.State>(State()) {
    data class State(
        var enabled: Boolean = true,
        var paletteSize: Int = DEFAULT_PALETTE_SIZE,
        var enableParentheses: Boolean = true,
        var enableBraces: Boolean = true,
        var enableBrackets: Boolean = true,
        var enableAngles: Boolean = true,
        var highlightXmlTagNames: Boolean = true,
        var highlightYamlKeys: Boolean = true,
        var disabledLanguagesRaw: String = "",
        // Rainbow variables
        var enableRainbowVariables: Boolean = true,
        // Indent guides
        var enableIndentGuides: Boolean = true,
        // Scope highlighting
        var enableScopeHighlighting: Boolean = true,
        // Language-specific overrides
        var enableJsxOverride: Boolean = true,
        var enableKotlinLambdaOverride: Boolean = true,
        // Color generator preferences (persisted so regeneration is reproducible)
        var colorGeneratorHue: String = "rainbow",
        var colorGeneratorLuminosity: String = "bright",
    )

    /**
     * Cached set of disabled language/extension entries.
     * Invalidated on every state change via [updateFrom] / [loadState].
     */
    @Volatile
    private var cachedDisabledEntries: Set<String>? = null

    fun currentState(): State = state

    fun updateFrom(newState: State) {
        cachedDisabledEntries = null
        updateState { normalize(newState) }
    }

    fun isLanguageDisabled(languageIdOrName: String): Boolean {
        val normalizedCandidate = languageIdOrName.trim().lowercase()
        if (normalizedCandidate.isEmpty()) {
            return false
        }
        return disabledEntries().contains(normalizedCandidate)
    }

    fun isFileExtensionDisabled(extension: String?): Boolean {
        val normalizedExtension = extension?.trim()?.trimStart('.')?.lowercase().orEmpty()
        if (normalizedExtension.isEmpty()) {
            return false
        }
        val entries = disabledEntries()
        return normalizedExtension in entries || ".${normalizedExtension}" in entries
    }

    private fun disabledEntries(): Set<String> {
        cachedDisabledEntries?.let { return it }
        val entries = state.disabledLanguagesRaw
            .split(',', '\n', ';')
            .asSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map(String::lowercase)
            .toSet()
        cachedDisabledEntries = entries
        return entries
    }

    override fun loadState(state: State) {
        cachedDisabledEntries = null
        super.loadState(normalize(state))
    }

    private fun normalize(state: State): State =
        state.copy(
            paletteSize = normalizePaletteSize(state.paletteSize),
            disabledLanguagesRaw = normalizeLanguages(state.disabledLanguagesRaw),
        )

    private fun normalizeLanguages(value: String): String =
        value
            .lineSequence()
            .map(String::trim)
            .joinToString("\n")
            .trim()

    private fun normalizePaletteSize(value: Int): Int = value.coerceIn(1, ColorfulBracketsColors.MAX_DEPTH)

    companion object {
        const val DEFAULT_PALETTE_SIZE: Int = 6

        fun getInstance(): ColorfulBracketsSettings = service()
    }
}
