package com.github.nievesj.colorfulbrackets.highlighting

import com.intellij.codeHighlighting.TextEditorHighlightingPass
import com.intellij.codeHighlighting.TextEditorHighlightingPassFactory
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile

class ColorfulBracketsHighlightingPassFactory(private val project: Project) : TextEditorHighlightingPassFactory,
    DumbAware {
    var passId: Int = -1

    override fun createHighlightingPass(psiFile: PsiFile, editor: Editor): TextEditorHighlightingPass? {
        if (editor.isOneLineMode) {
            return null
        }

        val projectService = project.service<ColorfulBracketsProjectService>()
        if (!projectService.shouldHighlight(psiFile, editor.document.textLength)) {
            return null
        }

        return ColorfulBracketsHighlightingPass(project, psiFile, editor.document, passId)
    }
}
