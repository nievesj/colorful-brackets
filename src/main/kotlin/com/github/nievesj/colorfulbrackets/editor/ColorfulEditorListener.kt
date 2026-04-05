package com.github.nievesj.colorfulbrackets.editor

import com.github.nievesj.colorfulbrackets.indent.IndentGuideEditorManager
import com.github.nievesj.colorfulbrackets.scope.ScopeHighlightManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import java.util.WeakHashMap

/**
 * Listens for editor creation/release events and attaches the per-editor
 * scope-highlight and indent-guide managers.
 *
 * Indent-guide coloring uses an editor-based [IndentGuideEditorManager] that
 * reacts to [com.intellij.openapi.editor.event.DocumentListener] events and
 * computes guides on a background thread.  This works for ALL file types
 * including C++ in Rider, where the daemon highlighting pipeline does not
 * schedule custom TextEditorHighlightingPass instances.
 */
class ColorfulEditorListener : EditorFactoryListener {
    private val scopeManagers = WeakHashMap<Editor, ScopeHighlightManager>()
    private val indentManagers = WeakHashMap<Editor, IndentGuideEditorManager>()

    override fun editorCreated(event: EditorFactoryEvent) {
        val editor = event.editor
        if (editor.isOneLineMode) return

        val scope = ScopeHighlightManager(editor)
        scope.install()
        scopeManagers[editor] = scope

        val indent = IndentGuideEditorManager(editor)
        indent.install()
        indentManagers[editor] = indent
    }

    override fun editorReleased(event: EditorFactoryEvent) {
        scopeManagers.remove(event.editor)?.uninstall()
        indentManagers.remove(event.editor)?.uninstall()
    }
}

