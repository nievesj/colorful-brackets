package com.github.nievesj.colorfulbrackets.highlighting

import com.intellij.codeHighlighting.TextEditorHighlightingPass
import com.intellij.codeHighlighting.TextEditorHighlightingPassFactory
import com.intellij.codeHighlighting.TextEditorHighlightingPassFactoryRegistrar
import com.intellij.codeHighlighting.TextEditorHighlightingPassRegistrar
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile

/**
 * Registers [IndentGuideHighlightingPass] in IntelliJ's daemon pipeline.
 *
 * Running inside the standard highlighting pipeline ensures the pass executes
 * for every file type — including C++ in Rider (ReSharper C++ engine) and
 * CLion Nova — where EditorFactoryListener-based approaches are unreliable.
 */
class IndentGuideHighlightingPassFactoryRegistrar :
    TextEditorHighlightingPassFactoryRegistrar, DumbAware {

    override fun registerHighlightingPassFactory(
        registrar: TextEditorHighlightingPassRegistrar,
        project: Project,
    ) {
        val factory = Factory(project)
        factory.passId = registrar.registerTextEditorHighlightingPass(
            factory,
            null,
            null,
            false,
            -1,
        )
    }

    private class Factory(private val project: Project) : TextEditorHighlightingPassFactory, DumbAware {
        var passId: Int = -1

        override fun createHighlightingPass(file: PsiFile, editor: Editor): TextEditorHighlightingPass? {
            if (editor.isOneLineMode) return null
            return IndentGuideHighlightingPass(project, editor, editor.document, passId)
        }
    }
}

