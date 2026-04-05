package com.github.nievesj.colorfulbrackets.indent

import com.github.nievesj.colorfulbrackets.colors.ColorfulBracketsColors
import com.github.nievesj.colorfulbrackets.settings.ColorfulBracketsSettings
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.editor.ex.MarkupModelEx
import com.intellij.openapi.editor.ex.RangeHighlighterEx
import com.intellij.openapi.editor.ex.util.EditorUtil
import com.intellij.openapi.editor.impl.event.MarkupModelListener
import com.intellij.openapi.editor.impl.view.EditorPainter
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.text.CharArrayUtil
import org.jetbrains.concurrency.CancellablePromise
import java.awt.Color
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.util.concurrent.Callable
import kotlin.math.abs
import kotlin.math.min

/**
 * Per-editor manager that computes and renders colored indent guide lines.
 *
 * Uses two complementary triggers so guides survive even when ReSharper C++
 * (or any other external Rider backend) wipes the markup model after its own
 * analysis pass:
 *
 * 1. [DocumentListener] — immediate reaction to text edits.
 * 2. [MarkupModelEx.addMarkupModelListener] — [MarkupModelListener.beforeRemoved]
 *    detects when ReSharper C++ removes one of our range highlighters from the
 *    markup model and immediately re-schedules a full re-apply.  The watcher is
 *    always cancelled *before* we remove our own highlighters so it never fires
 *    on self-induced removals.
 */
class IndentGuideEditorManager(private val editor: Editor) {

    private data class GuideInfo(
        val startLine: Int,
        val endLine: Int,    // exclusive
        val depth: Int,
        val indentCol: Int,
    )

    private val disposable = Disposer.newDisposable("IndentGuideEditorManager")

    @Volatile
    private var currentTask: CancellablePromise<*>? = null

    /** Disposable whose lifetime is tied to the current set of active markup watchers. */
    @Volatile
    private var watcherDisposable: com.intellij.openapi.Disposable? = null

    fun install() {
        editor.document.addDocumentListener(object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) {
                scheduleUpdate()
            }
        }, disposable)
        scheduleUpdate()
    }

    fun uninstall() {
        currentTask?.cancel()
        cancelMarkupWatcher()
        Disposer.dispose(disposable)
        clearHighlighters()
    }

    private fun scheduleUpdate() {
        currentTask?.cancel()
        currentTask = ReadAction.nonBlocking(Callable {
            val settings = ColorfulBracketsSettings.getInstance().currentState()
            if (!settings.enabled || !settings.enableIndentGuides) {
                emptyList()
            } else {
                val tabSize = EditorUtil.getTabSize(editor).coerceAtLeast(1)
                buildGuides(editor.document, tabSize)
            }
        })
            .expireWith(disposable)
            .coalesceBy(this)
            .finishOnUiThread(ModalityState.any()) { guides ->
                applyGuides(guides)
            }
            .submit(AppExecutorUtil.getAppExecutorService())
    }

    // ── EDT application ───────────────────────────────────────────────

    private fun applyGuides(guides: List<GuideInfo>) {
        if (editor.isDisposed) return
        // Cancel the watcher BEFORE removing our own highlighters so the
        // beforeRemoved callback never fires on self-induced removals.
        cancelMarkupWatcher()
        clearHighlighters()

        val settings = ColorfulBracketsSettings.getInstance().currentState()
        if (!settings.enabled || !settings.enableIndentGuides || guides.isEmpty()) return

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

            val key = ColorfulBracketsColors.keyForDepth(guide.depth, settings.paletteSize)
            val attrs = editor.colorsScheme.getAttributes(key)
            val fg = attrs?.foregroundColor ?: continue

            try {
                val hl = editor.markupModel.addRangeHighlighter(
                    null, startOff, endOff,
                    HighlighterLayer.SELECTION - 10,
                    HighlighterTargetArea.EXACT_RANGE,
                )
                hl.customRenderer = IndentLineRenderer(fg)
                newHighlighters.add(hl)
            } catch (_: Exception) { /* stale offsets — skip */ }
        }

        editor.putUserData(HIGHLIGHTERS_KEY, newHighlighters)

        // Watch for external removals (ReSharper C++ wipes the entire markup model
        // after its own analysis pass — this re-applies our guides immediately after).
        if (newHighlighters.isNotEmpty()) {
            installMarkupWatcher(newHighlighters)
        }
    }

    private fun clearHighlighters() {
        editor.getUserData(HIGHLIGHTERS_KEY)?.forEach {
            try { editor.markupModel.removeHighlighter(it) } catch (_: Exception) {}
        }
        editor.putUserData(HIGHLIGHTERS_KEY, emptyList())
    }

    /**
     * Subscribes a [MarkupModelListener] that detects when ReSharper C++ (or any
     * external engine) removes one of our indent-guide highlighters.  On detection
     * the watcher disposes itself and re-schedules a guide re-apply.
     */
    private fun installMarkupWatcher(ourHighlighters: List<RangeHighlighter>) {
        val mm = editor.markupModel as? MarkupModelEx ?: return
        val ourSet = HashSet<RangeHighlighter>(ourHighlighters)

        val wd = Disposer.newDisposable("IndentGuideMarkupWatcher")
        Disposer.register(disposable, wd)
        watcherDisposable = wd

        mm.addMarkupModelListener(wd, object : MarkupModelListener {
            override fun beforeRemoved(highlighter: RangeHighlighterEx) {
                if (highlighter in ourSet) {
                    // External engine removed one of our guides — cancel watcher and re-apply.
                    cancelMarkupWatcher()
                    scheduleUpdate()
                }
            }
        })
    }

    private fun cancelMarkupWatcher() {
        val wd = watcherDisposable
        watcherDisposable = null
        wd?.let { try { Disposer.dispose(it) } catch (_: Exception) {} }
    }

    // ── guide computation (runs under ReadAction on background thread) ─

    private fun buildGuides(document: Document, tabSize: Int): List<GuideInfo> {
        val lineCount = min(document.lineCount, MAX_LINES)
        if (lineCount < 2) return emptyList()

        val text = document.charsSequence

        // Step 1 — leading-whitespace column per line; −1 = blank / all-whitespace.
        val lineIndents = IntArray(lineCount) { -1 }
        for (i in 0 until lineCount) {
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
        }

        // Step 2 — propagate indent into blank lines from surrounding non-blank lines.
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

        // Step 4 — stack-based guide extraction.
        val guides = ArrayList<GuideInfo>()
        val lineStack = ArrayDeque<Int>()
        val indentStack = ArrayDeque<Int>()
        lineStack.addLast(0)
        indentStack.addLast(0)

        for (line in 1 until lineCount) {
            val cur = abs(lineIndents[line])

            while (indentStack.isNotEmpty() && cur <= indentStack.last()) {
                val level = indentStack.removeLast()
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

        // Drain remaining stack (guides reaching end of sampled region).
        while (indentStack.isNotEmpty()) {
            val level = indentStack.removeLast()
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
            val g2 = g as? Graphics2D ?: return
            val doc = editor.document
            val tl = doc.textLength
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

            val paintY1 = if (clip != null) maxOf(startY, clip.y) else startY
            val paintY2 = if (clip != null) minOf(endY, clip.y + clip.height) else endY
            if (paintY1 >= paintY2) return

            val oldColor = g2.color
            val oldHint = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING)
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = Color(color.red, color.green, color.blue, 120)
            g2.drawLine(x, paintY1, x, paintY2 - 1)
            g2.color = oldColor
            if (oldHint != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldHint)
        }
    }

    companion object {
        val HIGHLIGHTERS_KEY: Key<List<RangeHighlighter>> =
            Key.create("COLORFUL_BRACKETS_INDENT_HIGHLIGHTERS")
        private const val MAX_LINES = 8_000
    }
}
