package com.github.nievesj.colorfulbrackets.scope

import com.github.nievesj.colorfulbrackets.colors.ColorfulBracketsColors
import com.github.nievesj.colorfulbrackets.settings.ColorfulBracketsSettings
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseListener
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.editor.markup.TextAttributes
import java.awt.Color
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.KeyListener
import java.awt.event.MouseEvent

/**
 * Manages scope highlighting for a single editor.
 * Ctrl+RightClick highlights the current bracket scope.
 * Alt+RightClick highlights the outer bracket scope.
 * ESC dismisses highlighting.
 */
class ScopeHighlightManager(private val editor: Editor) : EditorMouseListener, KeyListener {
    private val highlighters = mutableListOf<RangeHighlighter>()

    fun install() {
        editor.addEditorMouseListener(this)
        editor.contentComponent.addKeyListener(this)
    }

    fun uninstall() {
        editor.removeEditorMouseListener(this)
        editor.contentComponent.removeKeyListener(this)
        clearHighlighters()
    }

    override fun mousePressed(event: EditorMouseEvent) {
        val mouseEvent = event.mouseEvent
        if (mouseEvent.button != MouseEvent.BUTTON3) return

        val settings = ColorfulBracketsSettings.getInstance().currentState()
        if (!settings.enabled || !settings.enableScopeHighlighting) return

        val isCtrl = (mouseEvent.modifiersEx and InputEvent.CTRL_DOWN_MASK) != 0 ||
            (mouseEvent.modifiersEx and InputEvent.META_DOWN_MASK) != 0
        val isAlt = (mouseEvent.modifiersEx and InputEvent.ALT_DOWN_MASK) != 0

        if (!isCtrl && !isAlt) return

        event.consume()
        val offset = editor.logicalPositionToOffset(editor.xyToLogicalPosition(mouseEvent.point))
        val text = editor.document.charsSequence

        if (isAlt) {
            highlightOuterScope(text, offset, settings.paletteSize)
        } else {
            highlightCurrentScope(text, offset, settings.paletteSize)
        }
    }

    override fun mouseClicked(event: EditorMouseEvent) {}
    override fun mouseReleased(event: EditorMouseEvent) {}

    override fun keyPressed(e: KeyEvent) {
        if (e.keyCode == KeyEvent.VK_ESCAPE && highlighters.isNotEmpty()) {
            clearHighlighters()
        }
    }

    override fun keyReleased(e: KeyEvent) {}
    override fun keyTyped(e: KeyEvent) {}

    private fun highlightCurrentScope(text: CharSequence, offset: Int, paletteSize: Int) {
        clearHighlighters()
        val scope = findEnclosingBracketScope(text, offset, 0) ?: return
        addScopeHighlight(scope, paletteSize)
    }

    private fun highlightOuterScope(text: CharSequence, offset: Int, paletteSize: Int) {
        clearHighlighters()
        val inner = findEnclosingBracketScope(text, offset, 0) ?: return
        val outer = findEnclosingBracketScope(text, inner.openOffset - 1, 0) ?: return
        addScopeHighlight(outer, paletteSize)
    }

    private fun addScopeHighlight(scope: BracketScope, paletteSize: Int) {
        val key = ColorfulBracketsColors.keyForDepth(scope.depth.coerceAtLeast(1), paletteSize)
        val attrs = editor.colorsScheme.getAttributes(key)
        val fg = attrs?.foregroundColor ?: Color(0x61AFEF)

        val textAttrs = TextAttributes()
        textAttrs.backgroundColor = Color(fg.red, fg.green, fg.blue, 25)

        try {
            val hl = editor.markupModel.addRangeHighlighter(
                scope.openOffset, scope.closeOffset + 1,
                HighlighterLayer.SELECTION - 5,
                textAttrs,
                HighlighterTargetArea.EXACT_RANGE,
            )
            highlighters.add(hl)
        } catch (_: Exception) {
        }
    }

    private fun clearHighlighters() {
        for (hl in highlighters) {
            try {
                editor.markupModel.removeHighlighter(hl)
            } catch (_: Exception) {
            }
        }
        highlighters.clear()
    }

    /**
     * Finds the enclosing bracket scope around [offset].
     * [skipCount] allows skipping inner scopes to find outer ones.
     */
    private fun findEnclosingBracketScope(text: CharSequence, offset: Int, skipCount: Int): BracketScope? {
        if (offset < 0 || offset >= text.length) return null

        // Walk backward to find unmatched opening bracket
        var depth = 0
        var skipped = 0
        var openOffset = -1
        var openBracket = ' '
        var bracketDepth = 0

        var i = offset
        while (i >= 0) {
            val c = text[i]
            when (c) {
                ')', '}', ']' -> depth++
                '(', '{', '[' -> {
                    if (depth > 0) {
                        depth--
                    } else {
                        if (skipped >= skipCount) {
                            openOffset = i
                            openBracket = c
                            break
                        }
                        skipped++
                    }
                }
            }
            i--
        }
        if (openOffset < 0) return null

        // Count nesting depth from file start
        var nd = 0
        for (k in 0 until openOffset) {
            when (text[k]) {
                '(', '{', '[' -> nd++
                ')', '}', ']' -> nd--
            }
        }
        bracketDepth = nd + 1

        // Walk forward to find matching closing bracket
        val closeBracket = when (openBracket) {
            '(' -> ')'; '{' -> '}'; '[' -> ']'; else -> return null
        }
        depth = 0
        var closeOffset = -1
        i = openOffset + 1
        while (i < text.length) {
            val c = text[i]
            if (c == openBracket) depth++
            else if (c == closeBracket) {
                if (depth > 0) depth--
                else { closeOffset = i; break }
            }
            i++
        }
        if (closeOffset < 0) return null

        return BracketScope(openOffset, closeOffset, bracketDepth)
    }

    private data class BracketScope(val openOffset: Int, val closeOffset: Int, val depth: Int)
}


