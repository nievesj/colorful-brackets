package com.github.nievesj.colorfulbrackets.adapters

import com.github.nievesj.colorfulbrackets.settings.ColorfulBracketsSettings
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/**
 * Runs on project open.  Applies language-specific color-scheme overrides
 * so that our rainbow bracket colors take precedence over built-in
 * highlighting for JSX and Kotlin lambda braces.
 */
class LanguageAdapterStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        val settings = ColorfulBracketsSettings.getInstance().currentState()
        if (!settings.enabled) return

        val scheme = EditorColorsManager.getInstance().globalScheme

        if (settings.enableJsxOverride) {
            clearForeground(scheme, "HTML_CODE")
        }
        if (settings.enableKotlinLambdaOverride) {
            clearForeground(scheme, "KOTLIN_FUNCTION_LITERAL_BRACES_AND_ARROW")
        }
    }

    private fun clearForeground(
        scheme: com.intellij.openapi.editor.colors.EditorColorsScheme,
        keyName: String,
    ) {
        try {
            val key = TextAttributesKey.find(keyName)
            val existing = scheme.getAttributes(key) ?: return
            if (existing.foregroundColor != null) {
                val cleared = existing.clone()
                cleared.foregroundColor = null
                scheme.setAttributes(key, cleared)
            }
        } catch (_: Exception) {
            // Key not found — language plugin not installed, safe to ignore
        }
    }
}


