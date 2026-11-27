package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.completion.*
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.icons.AllIcons
import com.intellij.patterns.PlatformPatterns
import com.intellij.openapi.project.DumbAware
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext

class WebIDLCompletionContributor : CompletionContributor(), DumbAware {
    init {
        extend(CompletionType.BASIC, PlatformPatterns.psiElement().withLanguage(WebIDLLanguage), WebIDLCompletionProvider())
    }
}

class WebIDLCompletionProvider : CompletionProvider<CompletionParameters>() {
    override fun addCompletions(parameters: CompletionParameters, context: ProcessingContext, resultSet: CompletionResultSet) {
        val position = parameters.position
        if (WebIDLParserDefinition.COMMENTS.contains(position.node.elementType) ||
            WebIDLParserDefinition.STRINGS.contains(position.node.elementType)) return
        val result = resultSet.withPrefixMatcher(CompletionUtil.findReferenceOrAlphanumericPrefix(parameters))
        val previous = PsiTreeUtil.prevVisibleLeaf(position)?.text
        val identifier = position.parent as? WebIDLPsiIdentifier

        fun words(names: Iterable<String>, label: String = "", priority: Double = 200.0) {
            for (name in names) {
                if (!result.prefixMatcher.prefixMatches(name)) continue
                val base = LookupElementBuilder.create(name).withTypeText(label, true)
                val lookup = when {
                    label.isEmpty() && name in collectionKeywords -> base.withTailText("<…>;", true)
                        .withInsertHandler { context, _ -> insertGeneric(context, true) }
                    label == "built-in type" && name in WebIDLGenericTypes.typeArities -> base.withTailText("<…>", true)
                        .withInsertHandler { context, _ -> insertGeneric(context, false) }
                    label.isEmpty() && name in spacedKeywords -> base.withInsertHandler { context, _ -> insertKeywordSpace(context) }
                    else -> base
                }
                result.addElement(PrioritizedLookupElement.withPriority(lookup, priority))
            }
        }
        fun declarations(roles: Set<IdentifierRole>, exclude: String? = null) {
            val candidates = completionDeclarations(parameters.position.project, parameters.originalFile,
                result.prefixMatcher::prefixMatches, roles)
            for ((name, role) in candidates.sortedBy { it.name }) {
                if (name == exclude) continue
                val icon = when (role) {
                    IdentifierRole.INTERFACE, IdentifierRole.CALLBACK_INTERFACE, IdentifierRole.MIXIN -> AllIcons.Nodes.Interface
                    IdentifierRole.ENUM -> AllIcons.Nodes.Enum
                    else -> AllIcons.Nodes.Class
                }
                val lookup = LookupElementBuilder.create(name).withIcon(icon)
                    .withTypeText(role.name.lowercase().replace('_', ' '), true)
                result.addElement(PrioritizedLookupElement.withPriority(lookup, 100.0))
            }
        }
        fun types() {
            when (previous) {
                "unsigned" -> words(listOf("short", "long", "long long"), "built-in type")
                "unrestricted" -> words(listOf("float", "double"), "built-in type")
                else -> {
                    words(builtinTypes, "built-in type")
                    if (previous != "const") declarations(typeRoles)
                }
            }
        }

        when (position.parent) {
            is WebIDLForwardedMemberName -> {
                words(webIDLForwardingAttributes(position.parent as WebIDLForwardedMemberName).map { it.text }.distinct(), "forwarded attribute")
                return
            }
            is WebIDLExtendedAttributeName -> {
                words(WebIDLExtendedAttributeName.knownNames, "extended attribute")
                return
            }
            is WebIDLGlobalName -> {
                val global = position.parent as WebIDLGlobalName
                if (global.node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME) {
                    val used = global.parent.children.filterIsInstance<WebIDLGlobalName>()
                        .filter { it !== global && it.node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME }.map { it.text }.toSet()
                    val names = findGlobalInterfaces(position.project, "*")
                        .flatMap { it.parent.children.filterIsInstance<WebIDLGlobalName>() }
                        .plus(PsiTreeUtil.findChildrenOfType(parameters.originalFile, WebIDLGlobalName::class.java)
                            .filter { it.parent.node.elementType == WebIDLStructure.DEFINITION &&
                                it.parent.children.filterIsInstance<WebIDLPsiIdentifier>().any { id -> id.role == IdentifierRole.INTERFACE } })
                        .filter { it.node.elementType == WebIDLStructure.GLOBAL_NAME }.map { it.text }.toSet() - used
                    words(names, "global name")
                    if (previous == "=") words(listOf("*"), "all globals", 90.0)
                }
                return
            }
        }
        if (insideAttributePayload(position)) return
        when (identifier?.role) {
            IdentifierRole.INTERFACE_PARENT, IdentifierRole.DICTIONARY_PARENT -> {
                val role = if (identifier.role == IdentifierRole.INTERFACE_PARENT) IdentifierRole.INTERFACE else IdentifierRole.DICTIONARY
                val owner = identifier.parent.children.filterIsInstance<WebIDLPsiIdentifier>().firstOrNull { it.role == role }
                declarations(setOf(role), owner?.text)
                return
            }
            IdentifierRole.INCLUDES_INTERFACE -> { declarations(setOf(IdentifierRole.INTERFACE)); return }
            IdentifierRole.INCLUDES_MIXIN -> { declarations(setOf(IdentifierRole.MIXIN)); return }
            IdentifierRole.PARTIAL_INTERFACE -> { declarations(setOf(IdentifierRole.INTERFACE)); return }
            IdentifierRole.PARTIAL_DICTIONARY -> { declarations(setOf(IdentifierRole.DICTIONARY)); return }
            IdentifierRole.PARTIAL_MIXIN -> { declarations(setOf(IdentifierRole.MIXIN)); return }
            IdentifierRole.PARTIAL_NAMESPACE -> { declarations(setOf(IdentifierRole.NAMESPACE)); return }
            IdentifierRole.TYPE_REFERENCE -> {
                when (previous) {
                    "readonly" -> words(listOf("attribute", "maplike", "setlike"))
                    "inherit" -> words(listOf("attribute"))
                    "static" -> { types(); words(listOf("readonly", "attribute")) }
                    "stringifier" -> { types(); words(listOf("attribute")) }
                    else -> {
                        types()
                        // A return type and a member keyword are both valid at the start of a member.
                        val member = PsiTreeUtil.findFirstParent(position) { it.node.elementType == WebIDLStructure.MEMBER }
                        if (member != null && atMemberStart(member, position)) {
                            val definition = PsiTreeUtil.findFirstParent(member) { it.node.elementType == WebIDLStructure.DEFINITION }
                            val ownerRole = definition?.children?.filterIsInstance<WebIDLPsiIdentifier>()?.firstOrNull()?.role
                            words(when (ownerRole) {
                                IdentifierRole.DICTIONARY, IdentifierRole.PARTIAL_DICTIONARY -> listOf("required")
                                IdentifierRole.NAMESPACE, IdentifierRole.PARTIAL_NAMESPACE -> listOf("readonly", "attribute", "const")
                                else -> listOf("readonly", "static", "attribute", "inherit", "const", "constructor",
                                    "stringifier", "getter", "setter", "deleter", "iterable", "async_iterable", "maplike", "setlike")
                            })
                        }
                    }
                }
                return
            }
            // Definition and member names are new declarations, not references to existing types.
            null -> Unit
            else -> {
                if (previous == "interface") words(listOf("mixin"))
                return
            }
        }
        // Incomplete top-level keywords can live in error PSI until a declaration is recognisable.
        if (PsiTreeUtil.getParentOfType(position, WebIDLBlockBodyPsiElement::class.java, false) != null) return
        words(when (previous) {
            "partial" -> listOf("interface", "interface mixin", "dictionary", "namespace")
            "callback" -> listOf("interface")
            else -> definitionKeywords
        })
    }

    private fun insertGeneric(context: InsertionContext, terminate: Boolean) {
        val offset = context.tailOffset
        context.setAddCompletionChar(false)
        if (context.document.charsSequence.getOrNull(offset) != '<') {
            context.document.insertString(offset, "<>")
            if (terminate) insertWebIDLSemicolon(context.editor, offset + 2)
        }
        context.tailOffset = offset + 1
        context.editor.caretModel.moveToOffset(offset + 1)
    }

    private fun insertKeywordSpace(context: InsertionContext) {
        val offset = context.tailOffset
        if (context.document.charsSequence.getOrNull(offset) !in setOf(' ', '\t')) context.document.insertString(offset, " ")
        if (context.completionChar == ' ') context.setAddCompletionChar(false)
        context.tailOffset = offset + 1
        context.editor.caretModel.moveToOffset(offset + 1)
    }

    private fun atMemberStart(member: PsiElement, position: PsiElement): Boolean {
        val lexer = WebIDLLexerProvider()
        lexer.start(member.text, 0, position.textOffset - member.textOffset, 0)
        var brackets = 0
        while (lexer.tokenType != null) {
            val text = lexer.tokenText
            if (text == "[") brackets++
            else if (text == "]") brackets--
            else if (brackets == 0 && lexer.tokenType != com.intellij.psi.TokenType.WHITE_SPACE &&
                !WebIDLParserDefinition.COMMENTS.contains(lexer.tokenType)) return false
            lexer.advance()
        }
        return true
    }

    private fun insideAttributePayload(position: PsiElement): Boolean {
        var leaf = PsiTreeUtil.prevVisibleLeaf(position)
        var brackets = 0
        while (leaf != null) {
            when (leaf.text) {
                "]" -> brackets++
                "[" -> if (brackets == 0) return true else brackets--
                ";" -> if (brackets == 0) return false
            }
            if (brackets == 0 && leaf.parent is WebIDLExtendedAttributeName) return true
            leaf = PsiTreeUtil.prevVisibleLeaf(leaf)
        }
        return false
    }

    companion object {
        private val typeRoles = WebIDLPsiIdentifier.DECLARATIONS - setOf(IdentifierRole.NAMESPACE, IdentifierRole.MIXIN)
        private val builtinTypes = WebIDLPsiParser.builtinTypes - setOf("iterable", "async_iterable", "maplike", "setlike") +
            setOf("unsigned short", "unsigned long", "unsigned long long", "long long", "unrestricted float", "unrestricted double")
        private val definitionKeywords = listOf("interface", "interface mixin", "dictionary", "namespace", "partial interface",
            "partial interface mixin", "partial dictionary", "partial namespace", "enum", "typedef", "callback", "callback interface")
        private val collectionKeywords = WebIDLGenericTypes.collectionArities.keys
        private val spacedKeywords = definitionKeywords.toSet() + setOf("mixin", "readonly", "static", "attribute", "inherit",
            "const", "getter", "setter", "deleter", "required")
    }
}
