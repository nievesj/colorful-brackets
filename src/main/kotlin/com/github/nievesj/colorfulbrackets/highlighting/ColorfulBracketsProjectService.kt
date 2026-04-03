package com.github.nievesj.colorfulbrackets.highlighting

import com.github.nievesj.colorfulbrackets.settings.ColorfulBracketsSettings
import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile

@Service(Service.Level.PROJECT)
class ColorfulBracketsProjectService(private val project: Project) {
    fun shouldHighlight(file: PsiFile, textLength: Int): Boolean {
        val settings = ColorfulBracketsSettings.getInstance()
        val state = settings.currentState()
        if (!state.enabled) return false
        if (file.fileType.isBinary) return false
        if (textLength > MAX_TEXT_LENGTH) return false
        if (settings.isFileExtensionDisabled(file.virtualFile?.extension ?: file.fileType.defaultExtension)) {
            return false
        }
        return !file.viewProvider.languages.any { lang ->
            settings.isLanguageDisabled(lang.id) || settings.isLanguageDisabled(lang.displayName)
        }
    }

    fun settingsState(): ColorfulBracketsSettings.State = ColorfulBracketsSettings.getInstance().currentState()

    fun restartHighlighting() {
        DaemonCodeAnalyzer.getInstance(project).restart()
    }

    companion object {
        private const val MAX_TEXT_LENGTH = 500_000
    }
}
