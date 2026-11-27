package dev.lukewarlow.intellijwebidlplugin

import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

internal data class WebIDLSourceToken(val text: String, val start: Int, val end: Int)

internal fun webIDLTokens(text: String): List<WebIDLSourceToken> {
    val lexer = WebIDLLexerProvider()
    lexer.start(text)
    return buildList {
        while (lexer.tokenType != null) {
            if (lexer.tokenType != com.intellij.psi.TokenType.WHITE_SPACE && !WebIDLParserDefinition.COMMENTS.contains(lexer.tokenType))
                add(WebIDLSourceToken(lexer.tokenText, lexer.tokenStart, lexer.tokenEnd))
            lexer.advance()
        }
    }
}

/** Arguments currently share their callable's PSI node; use balanced tokens to recover their bounds. */
internal fun webIDLArgumentText(argument: WebIDLPsiIdentifier): String {
    val owner = argument.parent
    val tokens = webIDLTokens(owner.text)
    val offset = argument.textOffset - owner.textOffset
    val nameIndex = tokens.indexOfFirst { it.start == offset }
    if (nameIndex < 0) return argument.text
    var depth = 0
    var start = nameIndex
    for (i in nameIndex - 1 downTo 0) {
        val text = tokens[i].text
        if (depth == 0 && text in setOf("(", ",")) { start = i + 1; break }
        if (text in setOf(")", "]", ">", "}")) depth++
        if (text in setOf("(", "[", "<", "{")) depth--
        start = i
    }
    depth = 0
    var end = tokens.size
    for (i in nameIndex + 1 until tokens.size) {
        val text = tokens[i].text
        if (depth == 0 && text in setOf(",", ")")) { end = i; break }
        if (text in setOf("(", "[", "<", "{")) depth++
        if (text in setOf(")", "]", ">", "}")) depth--
    }
    return owner.text.substring(tokens[start].start, tokens[end - 1].end).trim()
}

internal val webIDLPartialRoles = mapOf(
    IdentifierRole.INTERFACE to IdentifierRole.PARTIAL_INTERFACE,
    IdentifierRole.DICTIONARY to IdentifierRole.PARTIAL_DICTIONARY,
    IdentifierRole.MIXIN to IdentifierRole.PARTIAL_MIXIN,
    IdentifierRole.NAMESPACE to IdentifierRole.PARTIAL_NAMESPACE,
)

internal fun webIDLPrimaryRole(role: IdentifierRole) = webIDLPartialRoles.entries.firstOrNull { it.value == role }?.key ?: role

internal fun webIDLIsForwardInterface(declaration: WebIDLPsiIdentifier): Boolean = declaration.role == IdentifierRole.INTERFACE &&
    declaration.parent.children.none { it.node.elementType == WebIDLStructure.BODY } &&
    declaration.parent.text.trimEnd().endsWith(';')

/** Indexed primary and partial definitions, also including unsaved/current-file declarations. */
internal fun webIDLDefinitionParts(declaration: WebIDLPsiIdentifier, localFile: PsiFile = declaration.containingFile): List<WebIDLPsiIdentifier> {
    val primary = webIDLPrimaryRole(declaration.role)
    val roles = setOfNotNull(primary, webIDLPartialRoles[primary])
    return findWebIDLNamedSymbols(declaration.project, declaration.text, roles, localFile)
}

internal fun webIDLDeclaredMembers(definition: PsiElement): List<WebIDLPsiIdentifier> = definition.children
    .firstOrNull { it.node.elementType == WebIDLStructure.BODY }?.children.orEmpty().mapNotNull(::memberName)

internal fun webIDLIncludedMixins(declaration: WebIDLPsiIdentifier, localFile: PsiFile): List<WebIDLPsiIdentifier> {
    if (webIDLPrimaryRole(declaration.role) != IdentifierRole.INTERFACE) return emptyList()
    return findWebIDLNamedSymbols(declaration.project, declaration.text, setOf(IdentifierRole.INCLUDES_INTERFACE), localFile)
        .flatMap { it.parent.children.filterIsInstance<WebIDLPsiIdentifier>() }
        .filter { it.role == IdentifierRole.INCLUDES_MIXIN }
        .flatMap { findWebIDLDeclarations(it.project, it.text, setOf(IdentifierRole.MIXIN), localFile) }.distinct()
}

/** Members contributed directly by primary/partial definitions and included mixins, without interface ancestors. */
internal fun webIDLContributedMembers(declaration: WebIDLPsiIdentifier, localFile: PsiFile): List<WebIDLPsiIdentifier> =
    (webIDLDefinitionParts(declaration, localFile) + webIDLIncludedMixins(declaration, localFile)
        .flatMap { webIDLDefinitionParts(it, localFile) }).distinct().flatMap { webIDLDeclaredMembers(it.parent) }.distinct()

internal fun webIDLStaticMember(member: WebIDLPsiIdentifier): Boolean = webIDLTokens(member.parent.text)
    .takeWhile { it.start < member.textOffset - member.parent.textOffset }.let { tokens ->
        var brackets = 0
        tokens.any {
            when (it.text) {
                "[" -> { brackets++; false }
                "]" -> { brackets--; false }
                else -> brackets == 0 && it.text == "static"
            }
        }
    }

/** Compare written parameter types, ignoring argument names, attributes, and defaults. No overload-distinguishability analysis. */
internal fun webIDLOperationParameterKey(member: WebIDLPsiIdentifier): List<List<String>> = member.parent.children
    .filterIsInstance<WebIDLPsiIdentifier>().filter { it.role == IdentifierRole.ARGUMENT }.map { argument ->
        val tokens = webIDLTokens(webIDLArgumentText(argument))
        var brackets = 0
        val plain = tokens.mapNotNull {
            when (it.text) {
                "[" -> { brackets++; null }
                "]" -> { brackets--; null }
                else -> it.text.takeIf { brackets == 0 }
            }
        }
        // The declaration name is the last token before any default assignment.
        plain.takeWhile { it != "=" }.dropLast(1)
    }
