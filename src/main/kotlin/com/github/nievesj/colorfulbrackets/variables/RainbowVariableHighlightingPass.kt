package com.github.nievesj.colorfulbrackets.variables

import com.github.nievesj.colorfulbrackets.colors.RainbowVariableColors
import com.github.nievesj.colorfulbrackets.highlighting.ColorfulBracketsProjectService
import com.github.nievesj.colorfulbrackets.settings.ColorfulBracketsSettings
import com.intellij.codeHighlighting.TextEditorHighlightingPass
import com.intellij.codeInsight.daemon.impl.HighlightInfo
import com.intellij.codeInsight.daemon.impl.HighlightInfoType
import com.intellij.codeInsight.daemon.impl.UpdateHighlightersUtil
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Document
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiRecursiveElementWalkingVisitor
import com.intellij.psi.PsiElement

class RainbowVariableHighlightingPass(
    project: Project,
    private val psiFile: PsiFile,
    document: Document,
    private val passId: Int,
) : TextEditorHighlightingPass(project, document, false), DumbAware {
    private var infos: List<HighlightInfo> = emptyList()

    override fun doCollectInformation(progressIndicator: ProgressIndicator) {
        val projectService = myProject.service<ColorfulBracketsProjectService>()
        if (!projectService.shouldHighlight(psiFile, myDocument.textLength)) {
            infos = emptyList()
            return
        }
        val settings = projectService.settingsState()
        if (!settings.enableRainbowVariables) {
            infos = emptyList()
            return
        }
        infos = collectVariableHighlights(settings)
    }

    override fun doApplyInformationToEditor() {
        UpdateHighlightersUtil.setHighlightersToEditor(
            myProject, myDocument, 0, myDocument.textLength, infos, colorsScheme, passId,
        )
    }

    private fun collectVariableHighlights(settings: ColorfulBracketsSettings.State): List<HighlightInfo> {
        val highlights = ArrayList<HighlightInfo>(256)
        val paletteSize = RainbowVariableColors.MAX_VARIABLE_COLORS
        var elementCount = 0

        psiFile.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                if (++elementCount and 0xFFF == 0) {
                    ProgressManager.checkCanceled()
                }
                if (isIdentifierLeaf(element)) {
                    val text = element.text
                    if (text.isNotEmpty() && !COMMON_KEYWORDS.contains(text)) {
                        val key = RainbowVariableColors.keyForVariable(text, paletteSize)
                        val range = element.textRange
                        highlights += HighlightInfo
                            .newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES)
                            .range(range.startOffset, range.endOffset)
                            .textAttributes(key)
                            .needsUpdateOnTyping(true)
                            .createUnconditionally()
                    }
                }
                super.visitElement(element)
            }
        })
        return highlights
    }

    private fun isIdentifierLeaf(element: PsiElement): Boolean {
        if (element.firstChild != null) return false
        val node = element.node ?: return false
        val typeName = node.elementType.toString()
        return typeName.contains("IDENTIFIER", ignoreCase = true)
    }

    companion object {
        private val COMMON_KEYWORDS = setOf(
            // Java/Kotlin/C#/C++
            "abstract", "as", "assert", "async", "await", "base", "bool", "boolean", "break",
            "byte", "case", "catch", "char", "checked", "class", "const", "continue",
            "decimal", "default", "delegate", "do", "double", "dynamic", "else", "enum",
            "event", "explicit", "extern", "false", "final", "finally", "fixed", "float",
            "for", "foreach", "fun", "goto", "if", "implicit", "import", "in", "inline",
            "instanceof", "int", "interface", "internal", "is", "let", "lock", "long",
            "namespace", "native", "new", "null", "object", "operator", "out", "override",
            "package", "params", "private", "protected", "public", "readonly", "ref",
            "return", "sbyte", "sealed", "short", "sizeof", "stackalloc", "static",
            "string", "struct", "super", "switch", "synchronized", "template", "this",
            "throw", "throws", "transient", "true", "try", "typedef", "typeof", "uint",
            "ulong", "unchecked", "unsafe", "ushort", "using", "val", "var", "virtual",
            "void", "volatile", "when", "where", "while", "yield",
            // Python
            "and", "del", "from", "global", "lambda", "nonlocal", "not", "or", "pass",
            "raise", "with", "None", "True", "False", "def", "elif", "except",
            // JS/TS
            "arguments", "constructor", "debugger", "delete", "export", "extends",
            "function", "implements", "of", "prototype", "require", "type", "undefined",
            // Rust
            "crate", "dyn", "fn", "impl", "loop", "match", "mod", "move", "mut",
            "pub", "self", "Self", "trait", "unsafe", "use",
            // Go
            "chan", "defer", "fallthrough", "func", "go", "map", "range", "select",
        )
    }
}

