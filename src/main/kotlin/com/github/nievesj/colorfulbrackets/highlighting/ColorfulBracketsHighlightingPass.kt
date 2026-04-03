package com.github.nievesj.colorfulbrackets.highlighting

import com.github.nievesj.colorfulbrackets.colors.ColorfulBracketsColors
import com.github.nievesj.colorfulbrackets.settings.ColorfulBracketsSettings
import com.intellij.codeHighlighting.TextEditorHighlightingPass
import com.intellij.codeInsight.daemon.impl.HighlightInfo
import com.intellij.codeInsight.daemon.impl.HighlightInfoType
import com.intellij.codeInsight.daemon.impl.UpdateHighlightersUtil
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile
import java.util.ArrayDeque

class ColorfulBracketsHighlightingPass(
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
        infos = collectHighlights(psiFile, myDocument.charsSequence, settings)
    }

    override fun doApplyInformationToEditor() {
        UpdateHighlightersUtil.setHighlightersToEditor(
            myProject,
            myDocument,
            0,
            myDocument.textLength,
            infos,
            colorsScheme,
            passId,
        )
    }

    // ── bracket highlighting ────────────────────────────────────────

    private fun collectHighlights(
        file: PsiFile,
        text: CharSequence,
        settings: ColorfulBracketsSettings.State,
    ): List<HighlightInfo> {
        // Estimate: ~1 bracket per 20 chars on average → 2 highlights per pair
        val estimatedCapacity = (text.length / 10).coerceIn(16, 8192)
        val highlights = ArrayList<HighlightInfo>(estimatedCapacity)

        collectBracketHighlights(text, settings, highlights)
        collectXmlTagNameHighlights(file, text, settings, highlights)
        collectYamlKeyHighlights(file, text, settings, highlights)

        return highlights
    }

    private fun collectBracketHighlights(
        text: CharSequence,
        settings: ColorfulBracketsSettings.State,
        highlights: MutableList<HighlightInfo>,
    ) {
        val stack = ArrayDeque<OpenBracket>(64)
        val paletteSize = settings.paletteSize
        val len = text.length

        var index = 0
        while (index < len) {
            // Check cancellation every 4096 characters instead of every character
            if (index and CANCEL_CHECK_MASK == 0) {
                ProgressManager.checkCanceled()
            }

            when (text[index]) {
                '(' -> if (settings.enableParentheses) {
                    stack.addLast(OpenBracket('(', index, stack.size + 1))
                }
                '{' -> if (settings.enableBraces) {
                    stack.addLast(OpenBracket('{', index, stack.size + 1))
                }
                '[' -> if (settings.enableBrackets) {
                    stack.addLast(OpenBracket('[', index, stack.size + 1))
                }
                '<' -> if (settings.enableAngles && isAngleOpening(text, index, len)) {
                    stack.addLast(OpenBracket('<', index, stack.size + 1))
                }
                ')' -> if (settings.enableParentheses) {
                    popAndHighlight(stack, '(', index, paletteSize, highlights)
                }
                '}' -> if (settings.enableBraces) {
                    popAndHighlight(stack, '{', index, paletteSize, highlights)
                }
                ']' -> if (settings.enableBrackets) {
                    popAndHighlight(stack, '[', index, paletteSize, highlights)
                }
                '>' -> if (settings.enableAngles && isAngleClosing(text, index)) {
                    popAndHighlight(stack, '<', index, paletteSize, highlights)
                }
            }
            index++
        }
    }

    private fun popAndHighlight(
        stack: ArrayDeque<OpenBracket>,
        expectedOpenBracket: Char,
        closeOffset: Int,
        paletteSize: Int,
        highlights: MutableList<HighlightInfo>,
    ) {
        val openBracket = stack.peekLast() ?: return
        if (openBracket.bracket != expectedOpenBracket) return

        stack.removeLast()
        val key = ColorfulBracketsColors.keyForDepth(openBracket.depth, paletteSize)
        highlights += createHighlight(openBracket.offset, key)
        highlights += createHighlight(closeOffset, key)
    }

    // ── XML / HTML tag-name highlighting ────────────────────────────

    private fun collectXmlTagNameHighlights(
        file: PsiFile,
        text: CharSequence,
        settings: ColorfulBracketsSettings.State,
        highlights: MutableList<HighlightInfo>,
    ) {
        if (!settings.highlightXmlTagNames || !isXmlLikeFile(file)) return

        val len = text.length
        val tags = ArrayDeque<TagFrame>(32)
        var index = 0

        while (index < len) {
            if (index and CANCEL_CHECK_MASK == 0) {
                ProgressManager.checkCanceled()
            }

            if (text[index] != '<') {
                index++
                continue
            }

            // Skip comments, CDATA, processing instructions, declarations
            val skipTo = skipXmlSpecial(text, index, len)
            if (skipTo > index) {
                index = skipTo
                continue
            }

            var cursor = index + 1
            if (cursor >= len) break

            val isClosingTag = text[cursor] == '/'
            if (isClosingTag) cursor++

            // Skip whitespace between < and tag name
            while (cursor < len && text[cursor].isWhitespace()) cursor++

            val nameStart = cursor
            while (cursor < len && isXmlTagNameChar(text[cursor])) cursor++

            if (cursor == nameStart) {
                index++
                continue
            }

            val tagEnd = indexOfCharFrom(text, '>', cursor, len)
            if (tagEnd < 0) {
                // Unclosed tag — skip to end instead of stopping all processing
                break
            }

            val depth = if (isClosingTag) {
                matchingXmlTagDepth(tags, text, nameStart, cursor) ?: (tags.size + 1).coerceAtLeast(1)
            } else {
                tags.size + 1
            }

            highlights += createHighlight(
                nameStart,
                cursor,
                ColorfulBracketsColors.keyForDepth(depth, settings.paletteSize),
            )

            if (!isClosingTag && !isSelfClosingTag(text, tagEnd)) {
                tags.addLast(TagFrame(text.subSequence(nameStart, cursor).toString(), depth))
            }

            index = tagEnd + 1
        }
    }

    /**
     * Skips XML comments, CDATA, processing instructions, and declarations.
     * Returns the index after the skipped construct, or [offset] if nothing to skip.
     */
    private fun skipXmlSpecial(text: CharSequence, offset: Int, len: Int): Int {
        if (offset + 3 < len && text[offset + 1] == '!' && text[offset + 2] == '-' && text[offset + 3] == '-') {
            // <!-- comment -->
            val end = indexOfSubstring(text, "-->", offset + 4, len)
            return if (end >= 0) end + 3 else len
        }
        if (offset + 8 < len && text[offset + 1] == '!' && text[offset + 2] == '[') {
            // <![CDATA[ ... ]]>
            if (charSequenceRegionEquals(text, offset, "<![CDATA[", 9)) {
                val end = indexOfSubstring(text, "]]>", offset + 9, len)
                return if (end >= 0) end + 3 else len
            }
        }
        if (offset + 1 < len && text[offset + 1] == '?') {
            // <? ... ?>
            val end = indexOfSubstring(text, "?>", offset + 2, len)
            return if (end >= 0) end + 2 else len
        }
        if (offset + 1 < len && text[offset + 1] == '!') {
            // <! ... >
            val end = indexOfCharFrom(text, '>', offset + 2, len)
            return if (end >= 0) end + 1 else len
        }
        return offset
    }

    // ── YAML key highlighting ───────────────────────────────────────

    private fun collectYamlKeyHighlights(
        file: PsiFile,
        text: CharSequence,
        settings: ColorfulBracketsSettings.State,
        highlights: MutableList<HighlightInfo>,
    ) {
        if (!settings.highlightYamlKeys || !isYamlFile(file)) return

        val len = text.length
        val indentationStack = ArrayDeque<Int>(16)
        var lineStart = 0

        while (lineStart < len) {
            if (lineStart and CANCEL_CHECK_MASK == 0) {
                ProgressManager.checkCanceled()
            }

            val lineEndExclusive = indexOfCharFrom(text, '\n', lineStart, len).let { if (it < 0) len else it }

            // Fast-path: skip empty / very short lines
            if (lineEndExclusive > lineStart) {
                val contentStart = firstNonWhitespace(text, lineStart, lineEndExclusive)
                if (contentStart >= 0 && text[contentStart] != '#') {
                    val indentation = contentStart - lineStart
                    var keyStart = contentStart
                    if (text[keyStart] == '-') {
                        keyStart++
                        while (keyStart < lineEndExclusive && text[keyStart].isWhitespace()) keyStart++
                    }

                    val colonOffset = yamlColonOffset(text, keyStart, lineEndExclusive)
                    if (colonOffset > keyStart) {
                        var keyEnd = colonOffset
                        while (keyEnd > keyStart && text[keyEnd - 1].isWhitespace()) keyEnd--

                        if (keyEnd > keyStart) {
                            while (indentationStack.isNotEmpty() && indentation <= indentationStack.peekLast()) {
                                indentationStack.removeLast()
                            }
                            val depth = indentationStack.size + 1
                            highlights += createHighlight(
                                keyStart,
                                keyEnd,
                                ColorfulBracketsColors.keyForDepth(depth, settings.paletteSize),
                            )
                            indentationStack.addLast(indentation)
                        }
                    }
                }
            }

            lineStart = if (lineEndExclusive < len) lineEndExclusive + 1 else len
        }
    }

    /**
     * Finds the first unquoted colon in `text[start..endExclusive)`.
     * Works directly on CharSequence offsets — no substring allocation.
     */
    private fun yamlColonOffset(text: CharSequence, start: Int, endExclusive: Int): Int {
        var inSingleQuotes = false
        var inDoubleQuotes = false
        for (i in start until endExclusive) {
            when (text[i]) {
                '\'' -> if (!inDoubleQuotes) inSingleQuotes = !inSingleQuotes
                '"' -> if (!inSingleQuotes) inDoubleQuotes = !inDoubleQuotes
                '#' -> if (!inSingleQuotes && !inDoubleQuotes) return -1
                ':' -> if (!inSingleQuotes && !inDoubleQuotes) return i
            }
        }
        return -1
    }

    // ── highlight creation ──────────────────────────────────────────

    private fun createHighlight(offset: Int, key: TextAttributesKey): HighlightInfo =
        createHighlight(offset, offset + 1, key)

    private fun createHighlight(startOffset: Int, endOffset: Int, key: TextAttributesKey): HighlightInfo =
        HighlightInfo
            .newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES)
            .range(startOffset, endOffset)
            .textAttributes(key)
            .needsUpdateOnTyping(true)
            .createUnconditionally()

    // ── angle-bracket heuristics ────────────────────────────────────

    private fun isAngleOpening(text: CharSequence, offset: Int, len: Int): Boolean {
        if (offset + 1 >= len) return false
        val next = text[offset + 1]
        if (next.isWhitespace() || next == '=') return false

        if (offset > 0) {
            val prev = text[offset - 1]
            if (prev == '=' || prev == '-') return false
            if (prev.isWhitespace() && next.isLetterOrDigit()) return false
        }
        return true
    }

    private fun isAngleClosing(text: CharSequence, offset: Int): Boolean {
        if (offset == 0) return false
        val prev = text[offset - 1]
        if (prev.isWhitespace() || prev == '=' || prev == '-') return false

        if (offset + 1 < text.length) {
            val next = text[offset + 1]
            if (next == '=') return false
        }
        return true
    }

    // ── XML helpers ─────────────────────────────────────────────────

    /**
     * Compare tag name in `tags` stack without allocating a String for the closing tag.
     */
    private fun matchingXmlTagDepth(tags: ArrayDeque<TagFrame>, text: CharSequence, nameStart: Int, nameEnd: Int): Int? {
        val lastTag = tags.peekLast() ?: return null
        if (charSequenceEqualsIgnoreCase(lastTag.name, text, nameStart, nameEnd)) {
            tags.removeLast()
            return lastTag.depth
        }
        return null
    }

    private fun isSelfClosingTag(text: CharSequence, tagEnd: Int): Boolean {
        var i = tagEnd - 1
        while (i >= 0 && text[i].isWhitespace()) i--
        return i >= 0 && text[i] == '/'
    }

    private fun isXmlLikeFile(file: PsiFile): Boolean {
        val ext = file.virtualFile?.extension?.lowercase().orEmpty()
        return ext in XML_LIKE_EXTENSIONS
    }

    private fun isYamlFile(file: PsiFile): Boolean {
        val ext = file.virtualFile?.extension?.lowercase().orEmpty()
        return ext == "yml" || ext == "yaml"
    }

    private fun isXmlTagNameChar(c: Char): Boolean =
        c.isLetterOrDigit() || c == '_' || c == '-' || c == ':' || c == '.'

    // ── low-level char utilities (zero allocation) ──────────────────

    private fun firstNonWhitespace(text: CharSequence, start: Int, end: Int): Int {
        for (i in start until end) {
            if (!text[i].isWhitespace()) return i
        }
        return -1
    }

    private fun indexOfCharFrom(text: CharSequence, target: Char, start: Int, len: Int): Int {
        for (i in start until len) {
            if (text[i] == target) return i
        }
        return -1
    }

    private fun indexOfSubstring(text: CharSequence, needle: String, start: Int, len: Int): Int {
        val needleLen = needle.length
        if (needleLen == 0 || start > len - needleLen) return -1
        val limit = len - needleLen
        outer@ for (i in start..limit) {
            for (j in 0 until needleLen) {
                if (text[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun charSequenceRegionEquals(text: CharSequence, offset: Int, expected: String, length: Int): Boolean {
        if (offset + length > text.length) return false
        for (i in 0 until length) {
            if (text[offset + i] != expected[i]) return false
        }
        return true
    }

    private fun charSequenceEqualsIgnoreCase(str: String, text: CharSequence, start: Int, end: Int): Boolean {
        val length = end - start
        if (str.length != length) return false
        for (i in 0 until length) {
            if (str[i].lowercaseChar() != text[start + i].lowercaseChar()) return false
        }
        return true
    }

    // ── data classes ────────────────────────────────────────────────

    private data class OpenBracket(
        val bracket: Char,
        val offset: Int,
        val depth: Int,
    )

    private data class TagFrame(
        val name: String,
        val depth: Int,
    )

    companion object {
        /** Bitmask for cancellation check frequency — every 4096 characters. */
        private const val CANCEL_CHECK_MASK = 0xFFF

        private val XML_LIKE_EXTENSIONS = setOf(
            "xml", "xhtml", "html", "htm", "svg",
            "jsx", "tsx", "vue", "xsl", "xslt",
            "fxml", "xaml", "wsdl", "xsd", "plist",
        )
    }
}
