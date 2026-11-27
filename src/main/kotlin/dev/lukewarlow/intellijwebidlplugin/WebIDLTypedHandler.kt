package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.CodeInsightSettings
import com.intellij.codeInsight.editorActions.BackspaceHandlerDelegate
import com.intellij.codeInsight.editorActions.TypedHandlerDelegate
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.RangeMarker
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.util.PsiTreeUtil

private data class WebIDLTyping(val char: Char, val length: Int, val generic: Boolean, val terminate: Boolean)
private val typingKey = Key.create<WebIDLTyping>("webidl.typing")
private val semicolonsKey = Key.create<MutableList<RangeMarker>>("webidl.typed.semicolons")
private val deleteGenericKey = Key.create<Boolean>("webidl.delete.generic")
private val genericTypes = WebIDLGenericTypes.arities.keys
private val collections = WebIDLGenericTypes.collectionArities.keys

private fun autoSemicolons(editor: Editor): MutableList<RangeMarker> {
    val markers = editor.getUserData(semicolonsKey) ?: mutableListOf<RangeMarker>().also { editor.putUserData(semicolonsKey, it) }
    markers.removeAll { marker ->
        val obsolete = !marker.isValid || marker.endOffset - marker.startOffset != 1 ||
            editor.document.charsSequence.getOrNull(marker.startOffset) != ';'
        if (obsolete) marker.dispose()
        obsolete
    }
    return markers
}

internal fun insertWebIDLSemicolon(editor: Editor, offset: Int) {
    val document = editor.document
    var next = offset
    while (next < document.textLength && document.charsSequence[next].isWhitespace()) next++
    if (document.charsSequence.getOrNull(next) == ';') return
    document.insertString(offset, ";")
    autoSemicolons(editor).add(document.createRangeMarker(offset, offset + 1))
}

class WebIDLTypedHandler : TypedHandlerDelegate() {
    override fun beforeCharTyped(c: Char, project: Project, editor: Editor, file: PsiFile, fileType: FileType): Result {
        editor.putUserData(typingKey, null)
        if (file.language != WebIDLLanguage || editor.selectionModel.hasSelection()) return Result.CONTINUE
        val offset = editor.caretModel.offset
        if (c == ';') {
            val markers = autoSemicolons(editor)
            val marker = markers.firstOrNull { it.startOffset == offset }
            if (marker != null) {
                editor.caretModel.moveToOffset(offset + 1)
                markers.remove(marker)
                marker.dispose()
                return Result.STOP
            }
        }
        if (!CodeInsightSettings.getInstance().AUTOINSERT_PAIR_BRACKET || c !in "<({>") return Result.CONTINUE
        PsiDocumentManager.getInstance(project).commitDocument(editor.document)
        val previous = file.findElementAt((offset - 1).coerceAtLeast(0)) ?: return Result.CONTINUE
        val leaf = if (previous is PsiWhiteSpace) PsiTreeUtil.prevVisibleLeaf(previous) ?: return Result.CONTINUE else previous
        if (WebIDLParserDefinition.COMMENTS.contains(leaf.node.elementType) || WebIDLParserDefinition.STRINGS.contains(leaf.node.elementType)) return Result.CONTINUE
        val owner = PsiTreeUtil.findFirstParent(leaf) {
            it.node?.elementType == WebIDLStructure.MEMBER || it.node?.elementType == WebIDLStructure.DEFINITION
        } ?: return Result.CONTINUE
        val tokens = webIDLTokens(editor.document.charsSequence.subSequence(owner.textOffset, offset).toString()).map { it.text }
        var square = 0
        val plain = tokens.filter {
            when (it) {
                "[" -> { square++; false }
                "]" -> { square--; false }
                else -> square == 0
            }
        }
        if (square != 0) return Result.CONTINUE
        val angles = plain.count { it == "<" } - plain.count { it == ">" }
        val parens = plain.count { it == "(" } - plain.count { it == ")" }
        if (c == '>' && angles > 0 && editor.document.charsSequence.getOrNull(offset) == '>') {
            editor.caretModel.moveToOffset(offset + 1)
            return Result.STOP
        }
        val member = owner.node.elementType == WebIDLStructure.MEMBER
        val generic = c == '<' && plain.lastOrNull() in genericTypes
        val collection = member && angles == 0 && parens == 0 &&
            plain.dropWhile { it in setOf("readonly", "static") }.singleOrNull() in collections
        val role = definitionName(owner)?.role
        val body = c == '{' && "{" !in plain && ";" !in plain && role in setOf(IdentifierRole.INTERFACE, IdentifierRole.MIXIN, IdentifierRole.DICTIONARY,
            IdentifierRole.NAMESPACE, IdentifierRole.ENUM, IdentifierRole.CALLBACK_INTERFACE, IdentifierRole.PARTIAL_INTERFACE,
            IdentifierRole.PARTIAL_MIXIN, IdentifierRole.PARTIAL_DICTIONARY, IdentifierRole.PARTIAL_NAMESPACE)
        val callable = c == '(' && parens == 0 && angles == 0 && ";" !in plain && (
            member && (memberName(owner)?.takeIf { it.textRange.endOffset <= offset }?.role == IdentifierRole.OPERATION || plain.lastOrNull() == "constructor" ||
                plain.firstOrNull() in setOf("getter", "setter", "deleter", "legacycaller") && plain.size > 1) ||
                role == IdentifierRole.CALLBACK && "=" in plain && plain.lastOrNull() != "=")
        editor.putUserData(typingKey, WebIDLTyping(c, editor.document.textLength, generic, body || callable || generic && collection))
        return Result.CONTINUE
    }

    override fun charTyped(c: Char, project: Project, editor: Editor, file: PsiFile): Result {
        val pending = editor.getUserData(typingKey) ?: return Result.CONTINUE
        editor.putUserData(typingKey, null)
        if (pending.char != c || file.language != WebIDLLanguage) return Result.CONTINUE
        val close = when (c) { '<' -> '>'; '(' -> ')'; '{' -> '}'; else -> return Result.CONTINUE }
        val offset = editor.caretModel.offset
        if (c == '<' && pending.generic && editor.document.charsSequence.getOrNull(offset) != close)
            editor.document.insertString(offset, close.toString())
        if (pending.terminate && editor.document.textLength >= pending.length + 2 && editor.document.charsSequence.getOrNull(offset) == close)
            insertWebIDLSemicolon(editor, offset + 1)
        return Result.CONTINUE
    }
}

class WebIDLBackspaceHandler : BackspaceHandlerDelegate() {
    override fun beforeCharDeleted(c: Char, file: PsiFile, editor: Editor) {
        editor.putUserData(deleteGenericKey, false)
        if (file.language != WebIDLLanguage || editor.selectionModel.hasSelection() || !CodeInsightSettings.getInstance().AUTOINSERT_PAIR_BRACKET) return
        val close = when (c) { '<' -> '>'; '(' -> ')'; '{' -> '}'; else -> return }
        val offset = editor.caretModel.offset
        if (editor.document.charsSequence.getOrNull(offset) != close) return
        editor.putUserData(deleteGenericKey, c == '<')
        val markers = autoSemicolons(editor)
        val semicolon = markers.firstOrNull { it.startOffset == offset + 1 } ?: return
        editor.document.deleteString(semicolon.startOffset, semicolon.endOffset)
        markers.remove(semicolon)
        semicolon.dispose()
    }

    override fun charDeleted(c: Char, file: PsiFile, editor: Editor): Boolean {
        val generic = editor.getUserData(deleteGenericKey) == true
        editor.putUserData(deleteGenericKey, null)
        val offset = editor.caretModel.offset
        if (generic && editor.document.charsSequence.getOrNull(offset) == '>') {
            editor.document.deleteString(offset, offset + 1)
            return true
        }
        return false
    }
}
