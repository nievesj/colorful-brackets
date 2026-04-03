package com.github.nievesj.colorfulbrackets.highlighting

import com.github.nievesj.colorfulbrackets.colors.ColorfulBracketsColors
import com.github.nievesj.colorfulbrackets.settings.ColorfulBracketsSettings
import com.intellij.codeHighlighting.TextEditorHighlightingPass
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.ex.util.EditorUtil
import com.intellij.openapi.editor.impl.view.EditorPainter
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.util.text.CharArrayUtil
import java.awt.Color
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import kotlin.math.abs
import kotlin.math.min

/**
 * Daemon-pipeline pass that colours EVERY indent guide line in the document.
 *
 * Running inside IntelliJ's standard highlighting pipeline means this pass fires
 * after every ReSharper / CLion-Nova analysis cycle in Rider — which is what keeps
 * coloured indent guides alive in C++ files (where EditorFactoryListener-based
 * approaches are cleared by the ReSharper engine after it finishes its own analysis).
 *
 * Algorithm mirrors the IntelliJ IndentsPass / Rainbow-Brackets RainbowIndentsPass
 * indent-calculation approach.  For each detected indent-guide span we add a
 * [RangeHighlighter] with a [CustomHighlighterRenderer] that draws a 1-px coloured
 * vertical line at the correct column.  The highlighter layer is above
 * [HighlighterLayer.GUARDED_BLOCKS] so our coloured lines are rendered on top of
 * IntelliJ's built-in grey guide lines.
 */
class IndentGuideHighlightingPass(
    project: Project,
    private val editor: Editor,
    document: Document,
    @Suppress("UNUSED_PARAMETER") passId: Int,
) : TextEditorHighlightingPass(project, document, false), DumbAware {

    private data class GuideInfo(
        val startLine: Int,
        val endLine: Int,    // exclusive upper bound
        val depth: Int,
        val indentCol: Int,  // leading-whitespace column = horizontal guide position
    )

    /** Guides collected on the background thread.  null = nothing changed, skip apply. */
    @Volatile private var collected: List<GuideInfo>? = null

    // ── background collection ─────────────────────────────────────────

    override fun doCollectInformation(progress: ProgressIndicator) {
        val settings = ColorfulBracketsSettings.getInstance().currentState()
        if (!settings.enabled || !settings.enableIndentGuides) {
            collected = emptyList()
            return
        }
        val tabSize = EditorUtil.getTabSize(editor).coerceAtLeast(1)
        collected = buildGuides(tabSize, progress)
    }

    // ── EDT application ───────────────────────────────────────────────

    override fun doApplyInformationToEditor() {
        val guides = collected ?: return  // null = nothing to do

        // Clear any guides we previously added.
        editor.getUserData(HIGHLIGHTERS_KEY)?.forEach {
            try { editor.markupModel.removeHighlighter(it) } catch (_: Exception) {}
        }

        val settings = ColorfulBracketsSettings.getInstance().currentState()
        if (!settings.enabled || !settings.enableIndentGuides || guides.isEmpty()) {
            editor.putUserData(HIGHLIGHTERS_KEY, emptyList())
            return
        }

        val doc = editor.document
        val newHighlighters = ArrayList<RangeHighlighter>(guides.size)

        for (guide in guides) {
            if (guide.startLine >= doc.lineCount || guide.endLine <= guide.startLine) continue
            val startOff = doc.getLineStartOffset(guide.startLine)
            val endOff = if (guide.endLine < doc.lineCount) {
                doc.getLineStartOffset(guide.endLine)
            } else {
                doc.textLength
            }
            if (startOff >= endOff) continue

            val key   = ColorfulBracketsColors.keyForDepth(guide.depth, settings.paletteSize)
            val attrs = editor.colorsScheme.getAttributes(key)
            val fg    = attrs?.foregroundColor ?: continue

            try {
                val hl = editor.markupModel.addRangeHighlighter(
                    null, startOff, endOff,
                    HighlighterLayer.SELECTION - 10,   // above built-in grey guides
                    HighlighterTargetArea.EXACT_RANGE,
                )
                hl.customRenderer = IndentLineRenderer(fg)
                newHighlighters.add(hl)
            } catch (_: Exception) { /* stale offsets — skip */ }
        }

        editor.putUserData(HIGHLIGHTERS_KEY, newHighlighters)
    }

    // ── guide computation ──────────────────────────────────────────────

    private fun buildGuides(tabSize: Int, progress: ProgressIndicator): List<GuideInfo> {
        val lineCount = min(document.lineCount, MAX_LINES)
        if (lineCount < 2) return emptyList()

        val text = document.charsSequence

        // Step 1 — leading-whitespace column per line; −1 = blank / all-whitespace.
        val lineIndents = IntArray(lineCount) { -1 }
        for (i in 0 until lineCount) {
            if (i and 0xFF == 0) ProgressManager.checkCanceled()
            val s = document.getLineStartOffset(i)
            val e = document.getLineEndOffset(i)
            if (s == e) continue
            var col = 0
            var off = s
            loop@ while (off < e) {
                when (text[off]) {
                    ' '  -> col++
                    '\t' -> col = (col / tabSize + 1) * tabSize
                    else -> { lineIndents[i] = col; break@loop }
                }
                off++
            }
            // off == e → all whitespace → leave -1
        }

        // Step 2 — propagate indent into blank lines from surrounding non-blank lines
        //           (same logic as IntelliJ IndentsPass).
        var topIndent = 0
        var i = 0
        while (i < lineCount) {
            if (lineIndents[i] >= 0) {
                topIndent = lineIndents[i]
            } else {
                val blankStart = i
                while (i < lineCount && lineIndents[i] < 0) i++
                val bottomIndent = if (i < lineCount) lineIndents[i] else topIndent
                val fill = -min(topIndent, bottomIndent)
                for (b in blankStart until i) lineIndents[b] = fill
                i--
            }
            i++
        }

        // Step 3 — detect most-common positive indent increment as the indent unit.
        val indentUnit = detectIndentUnit(lineIndents, tabSize)

        // Step 4 — stack-based guide extraction (mirrors IndentsPass.buildDescriptors).
        val guides      = ArrayList<GuideInfo>()
        val lineStack   = ArrayDeque<Int>()
        val indentStack = ArrayDeque<Int>()
        lineStack.addLast(0)
        indentStack.addLast(0)

        for (line in 1 until lineCount) {
            if (line and 0xFF == 0) ProgressManager.checkCanceled()
            val cur = abs(lineIndents[line])

            while (indentStack.isNotEmpty() && cur <= indentStack.last()) {
                val level     = indentStack.removeLast()
                val startLine = lineStack.removeLast()
                if (level > 0) {
                    for (scan in startLine until line) {
                        if (level != abs(lineIndents[scan])) {
                            val depth = level / indentUnit
                            if (depth > 0) guides.add(GuideInfo(startLine, line, depth, level))
                            break
                        }
                    }
                }
            }

            val prevIndent = abs(lineIndents[line - 1])
            if (cur - prevIndent > 1) {
                lineStack.addLast(line - 1)
                indentStack.addLast(prevIndent)
            }
        }

        // Drain the remaining stack (guides that reach the end of the sampled region).
        while (indentStack.isNotEmpty()) {
            val level     = indentStack.removeLast()
            val startLine = lineStack.removeLast()
            if (level > 0) {
                val depth = level / indentUnit
                if (depth > 0) guides.add(GuideInfo(startLine, lineCount, depth, level))
            }
        }

        return guides
    }

    private fun detectIndentUnit(lineIndents: IntArray, tabSize: Int): Int {
        val counts = HashMap<Int, Int>(16)
        var prev = -1
        for (v in lineIndents) {
            val cur = abs(v)
            if (prev >= 0) {
                val d = cur - prev
                if (d > 0) counts[d] = (counts[d] ?: 0) + 1
            }
            prev = cur
        }
        return (counts.entries.maxByOrNull { it.value }?.key ?: tabSize).coerceAtLeast(1)
    }

    // ── renderer ──────────────────────────────────────────────────────

    private class IndentLineRenderer(
        private val color: Color,
    ) : CustomHighlighterRenderer {

        override fun paint(editor: Editor, highlighter: RangeHighlighter, g: Graphics) {
            val g2  = g as? Graphics2D ?: return
            val doc = editor.document
            val tl  = doc.textLength
            if (tl == 0) return

            val startOffset = highlighter.startOffset.coerceAtMost(tl)
            val endOffset = highlighter.endOffset.coerceAtMost(tl)
            val startLine = doc.getLineNumber(startOffset.coerceAtMost((tl - 1).coerceAtLeast(0)))

            val lineStart = doc.getLineStartOffset(startLine)
            val lineEnd = doc.getLineEndOffset(startLine)
            val chars = doc.charsSequence
            val anchorOffset = CharArrayUtil.shiftForward(chars, lineStart, lineEnd, " \t")
            if (anchorOffset >= tl) return

            val startPosition = editor.offsetToVisualPosition(anchorOffset)
            if (startPosition.column <= 0) return

            val startPoint = editor.visualPositionToXY(startPosition)
            val x = startPoint.x + EditorPainter.getIndentGuideShift(editor)
            val startY = startPoint.y + editor.lineHeight

            val endPosition = editor.offsetToVisualPosition(endOffset)
            val endPoint = editor.visualPositionToXY(endPosition)
            var endY = endPoint.y
            if (endPosition.line == editor.offsetToVisualPosition(tl).line) {
                endY += editor.lineHeight
            }

            val clip = g.clipBounds
            if (clip != null && (clip.y >= endY || clip.y + clip.height <= startY)) return

            val paintY1 = if (clip != null) maxOf(startY, clip.y)               else startY
            val paintY2 = if (clip != null) minOf(endY,   clip.y + clip.height) else endY
            if (paintY1 >= paintY2) return

            val oldColor = g2.color
            val oldHint  = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING)
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = Color(color.red, color.green, color.blue, 120)
            g2.drawLine(x, paintY1, x, paintY2 - 1)
            g2.color = oldColor
            if (oldHint != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldHint)
        }
    }

    // ── companion ─────────────────────────────────────────────────────

    companion object {
        /** Editor key that holds the list of currently-active indent-guide highlighters. */
        val HIGHLIGHTERS_KEY: Key<List<RangeHighlighter>> =
            Key.create("COLORFUL_BRACKETS_INDENT_HIGHLIGHTERS")

        /** Maximum lines to scan — keeps background computation fast on huge files. */
        private const val MAX_LINES = 8_000
    }
}
