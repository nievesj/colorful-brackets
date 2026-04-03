package com.github.nievesj.colorfulbrackets.variables

import com.github.nievesj.colorfulbrackets.highlighting.ColorfulBracketsProjectService
import com.intellij.codeHighlighting.TextEditorHighlightingPass
import com.intellij.codeHighlighting.TextEditorHighlightingPassFactory
import com.intellij.codeHighlighting.TextEditorHighlightingPassFactoryRegistrar
import com.intellij.codeHighlighting.TextEditorHighlightingPassRegistrar
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile

class RainbowVariablePassFactoryRegistrar : TextEditorHighlightingPassFactoryRegistrar, DumbAware {
    override fun registerHighlightingPassFactory(
        registrar: TextEditorHighlightingPassRegistrar,
        project: Project,
    ) {
        val factory = Factory(project)
        factory.passId = registrar.registerTextEditorHighlightingPass(factory, null, null, false, -1)
    }

    private class Factory(private val project: Project) : TextEditorHighlightingPassFactory, DumbAware {
        var passId: Int = -1

        override fun createHighlightingPass(psiFile: PsiFile, editor: Editor): TextEditorHighlightingPass? {
            if (editor.isOneLineMode) return null
            val svc = project.service<ColorfulBracketsProjectService>()
            if (!svc.shouldHighlight(psiFile, editor.document.textLength)) return null
            if (!svc.settingsState().enableRainbowVariables) return null
            return RainbowVariableHighlightingPass(project, psiFile, editor.document, passId)
        }
    }
}

