package com.github.nievesj.colorfulbrackets.highlighting

import com.intellij.codeHighlighting.TextEditorHighlightingPassFactoryRegistrar
import com.intellij.codeHighlighting.TextEditorHighlightingPassRegistrar
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project

class ColorfulBracketsHighlightingPassFactoryRegistrar : TextEditorHighlightingPassFactoryRegistrar, DumbAware {
    override fun registerHighlightingPassFactory(
        textEditorHighlightingPassRegistrar: TextEditorHighlightingPassRegistrar,
        project: Project,
    ) {
        val factory = ColorfulBracketsHighlightingPassFactory(project)
        factory.passId = textEditorHighlightingPassRegistrar.registerTextEditorHighlightingPass(
            factory,
            null,
            null,
            false,
            -1,
        )
    }
}
