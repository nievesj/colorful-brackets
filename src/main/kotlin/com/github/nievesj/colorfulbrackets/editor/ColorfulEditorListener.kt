package com.github.nievesj.colorfulbrackets.editor

import com.github.nievesj.colorfulbrackets.scope.ScopeHighlightManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import java.util.WeakHashMap

/**
 * Listens for editor creation/release events and attaches the per-editor
 * scope-highlight manager.
 *
 * Indent-guide coloring is handled entirely by [com.github.nievesj.colorfulbrackets
 * .highlighting.IndentGuideHighlightingPass] which runs in the daemon pipeline and
 * therefore works for all file types including C++ in Rider.
 */
class ColorfulEditorListener : EditorFactoryListener {
    private val scopeManagers = WeakHashMap<Editor, ScopeHighlightManager>()

    override fun editorCreated(event: EditorFactoryEvent) {
        val editor = event.editor
        if (editor.isOneLineMode) return
        val scope = ScopeHighlightManager(editor)
        scope.install()
        scopeManagers[editor] = scope
    }

    override fun editorReleased(event: EditorFactoryEvent) {
        scopeManagers.remove(event.editor)?.uninstall()
    }
}

