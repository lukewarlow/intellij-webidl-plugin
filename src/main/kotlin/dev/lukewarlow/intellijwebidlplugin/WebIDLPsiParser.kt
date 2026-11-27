package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lang.ASTNode
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.tree.IElementType

/** An error-tolerant editor parser. Every recovery path consumes input, with bounded nesting. */
class WebIDLPsiParser : PsiParser {
    override fun parse(root: IElementType, builder: PsiBuilder): ASTNode {
        buildTree(root, builder)
        return builder.treeBuilt
    }

    /** Indexing uses the same markers through the light tree, without creating AST/PSI objects. */
    internal fun buildTree(root: IElementType, builder: PsiBuilder) {
        val file = builder.mark()
        while (!builder.eof()) {
            ProgressManager.checkCanceled()
            val start = builder.currentOffset
            definition(builder)
            if (builder.currentOffset == start) {
                val error = builder.mark()
                builder.advanceLexer()
                error.error("Expected a WebIDL definition")
            }
        }
        file.done(root)
    }

    private fun definition(b: PsiBuilder) {
        val definition = b.mark()
        while (b.tokenText == "[") group(b, "]", attributeNames = true)
        val partial = b.tokenText == "partial"
        if (partial) b.advanceLexer()
        val callback = b.tokenText == "callback"
        if (callback) b.advanceLexer()
        // Gecko's callback constructor declarations otherwise share callback syntax.
        if (callback && b.tokenText == "constructor") b.advanceLexer()
        val keyword = b.tokenText
        var role = when (keyword) {
            "interface" -> if (partial) IdentifierRole.PARTIAL_INTERFACE else if (callback) IdentifierRole.CALLBACK_INTERFACE else IdentifierRole.INTERFACE
            "dictionary" -> if (partial) IdentifierRole.PARTIAL_DICTIONARY else IdentifierRole.DICTIONARY
            "namespace" -> if (partial) IdentifierRole.PARTIAL_NAMESPACE else IdentifierRole.NAMESPACE
            "enum" -> IdentifierRole.ENUM
            "typedef" -> IdentifierRole.TYPEDEF
            else -> if (callback) IdentifierRole.CALLBACK else null
        }
        if (role == null) {
            if (isIdentifier(b) && b.lookAhead(1) == token(WebIDLTokens.Includes)) {
                identifier(b, IdentifierRole.INCLUDES_INTERFACE)
                b.advanceLexer()
                expectIdentifier(b, IdentifierRole.INCLUDES_MIXIN)
                semicolon(b)
                definition.done(WebIDLStructure.DEFINITION)
                return
            }
            definition.drop()
            return
        }
        if (role != IdentifierRole.CALLBACK) b.advanceLexer()
        if (keyword == "interface" && b.tokenText == "mixin") {
            b.advanceLexer()
            role = if (partial) IdentifierRole.PARTIAL_MIXIN else IdentifierRole.MIXIN
        }
        if (keyword == "typedef") {
            type(b)
            expectIdentifier(b, role)
            recoverMember(b)
            semicolon(b)
        } else {
            expectIdentifier(b, role)
            // Gecko declares external/native interfaces without an IDL body (e.g. interface Principal;).
            if (role == IdentifierRole.INTERFACE && b.tokenText == ";") {
                b.advanceLexer()
                definition.done(WebIDLStructure.DEFINITION)
                return
            }
            if (b.tokenText == ":") {
                b.advanceLexer()
                expectIdentifier(b, if (keyword == "dictionary") IdentifierRole.DICTIONARY_PARENT else IdentifierRole.INTERFACE_PARENT)
            }
            if (role == IdentifierRole.CALLBACK) {
                if (b.tokenText == "=") b.advanceLexer() else b.error("Expected '='")
                type(b)
                if (b.tokenText == "(") arguments(b) else b.error("Expected '('")
                recoverMember(b)
                semicolon(b)
            } else if (b.tokenText == "{") {
                body(b, keyword == "enum", keyword == "dictionary")
                semicolon(b)
            } else b.error("Expected '{'")
        }
        definition.done(WebIDLStructure.DEFINITION)
    }

    private fun body(b: PsiBuilder, enum: Boolean, dictionary: Boolean) {
        val body = b.mark()
        b.advanceLexer()
        while (!b.eof() && b.tokenText != "}" && !isDefinitionStart(b)) {
            ProgressManager.checkCanceled()
            val member = b.mark()
            if (enum) {
                while (!b.eof() && b.tokenText != "}" && !isDefinitionStart(b)) b.advanceLexer()
            } else {
                member(b, dictionary)
                recoverMember(b)
                if (b.tokenText == ";") b.advanceLexer() else b.error("Expected ';'")
            }
            member.done(WebIDLStructure.MEMBER)
        }
        if (b.tokenText == "}") b.advanceLexer() else b.error("Expected '}'")
        body.done(WebIDLStructure.BODY)
    }

    private fun member(b: PsiBuilder, dictionary: Boolean) {
        while (b.tokenText == "[") group(b, "]", attributeNames = true)
        while (b.tokenText in modifiers) b.advanceLexer()
        // Gecko's HTMLAllCollection still uses legacycaller with an anonymous union-returning operation.
        if (b.tokenText == "legacycaller" && b.lookAhead(1) == token(WebIDLTokens.LParen)) b.advanceLexer()
        if (b.tokenText == ";" || b.tokenText == "}") return // bare stringifier
        if (b.tokenText == "constructor") {
            b.advanceLexer()
            if (b.tokenText == "(") arguments(b) else b.error("Expected '('")
            return
        }
        val attribute = b.tokenText == "attribute"
        val constant = b.tokenText == "const"
        if (attribute || constant) b.advanceLexer()
        val collection = b.tokenText in setOf("iterable", "async_iterable", "maplike", "setlike")
        type(b)
        if (!collection) {
            if (isDefinitionStart(b)) b.error("Expected member name")
            else if (isIdentifier(b) || b.tokenText in argumentKeywords) {
                identifier(b, when {
                    dictionary -> IdentifierRole.DICTIONARY_MEMBER
                    attribute -> IdentifierRole.ATTRIBUTE
                    constant -> IdentifierRole.CONSTANT
                    else -> IdentifierRole.OPERATION
                })
            } else if (b.tokenText != "(") b.error("Expected member name")
        }
        if (b.tokenText == "(") arguments(b)
        else if (!dictionary && !attribute && !constant && !collection) b.error("Expected '(' after operation name")
        if (b.tokenText == "=") {
            b.advanceLexer()
            value(b, setOf(";", "}"))
        }
    }

    private fun arguments(b: PsiBuilder) {
        b.advanceLexer()
        while (!b.eof() && b.tokenText !in setOf(")", ";", "}") && !isDefinitionStart(b)) {
            val start = b.currentOffset
            while (b.tokenText == "[") group(b, "]", attributeNames = true)
            if (b.tokenText == "optional") b.advanceLexer()
            type(b)
            if (b.tokenText == "...") b.advanceLexer()
            if (!isDefinitionStart(b) && (isIdentifier(b) || b.tokenText in argumentKeywords))
                identifier(b, IdentifierRole.ARGUMENT)
            else b.error("Expected argument name")
            if (b.tokenText == "=") {
                b.advanceLexer()
                value(b, setOf(",", ")", ";", "}"))
            }
            if (b.tokenText == ",") b.advanceLexer()
            else if (b.tokenText != ")") {
                b.error("Expected ',' or ')'")
                if (b.currentOffset == start && !b.eof()) b.advanceLexer()
                break
            }
        }
        if (b.tokenText == ")") b.advanceLexer() else b.error("Expected ')'")
    }

    private fun type(b: PsiBuilder, depth: Int = 0) {
        if (depth >= 128) { b.error("Type nesting too deep"); return }
        while (b.tokenText == "[") group(b, "]", attributeNames = true)
        if (b.tokenText == "(") {
            b.advanceLexer()
            type(b, depth + 1)
            while (b.tokenText == "or") { b.advanceLexer(); type(b, depth + 1) }
            if (b.tokenText == ")") b.advanceLexer() else b.error("Expected ')'")
        } else {
            val builtin = b.mark()
            if (b.tokenText == "unsigned" || b.tokenText == "unrestricted") b.advanceLexer()
            val name = b.tokenText
            if (name in builtinTypes) {
                b.advanceLexer()
                if (name == "long" && b.tokenText == "long") b.advanceLexer()
                builtin.done(WebIDLStructure.BUILTIN_TYPE)
            } else {
                builtin.drop()
                if (isIdentifier(b)) identifier(b, IdentifierRole.TYPE_REFERENCE)
                else { b.error("Expected type"); return }
            }
            val arity = WebIDLGenericTypes.arities[name]
            if (b.tokenText == "<") {
                b.advanceLexer()
                var argumentCount = 1
                type(b, depth + 1)
                while (b.tokenText == ",") { b.advanceLexer(); type(b, depth + 1); argumentCount++ }
                if (arity != null && argumentCount !in arity) {
                    val expected = if (arity.first == arity.last) arity.first.toString() else "${arity.first} or ${arity.last}"
                    b.error("Expected $expected type argument${if (arity.last == 1) "" else "s"} for $name")
                }
                if (b.tokenText == ">") b.advanceLexer() else b.error("Expected '>'")
            } else if (arity != null) b.error("Expected '<' and type arguments after $name")
        }
        if (b.tokenText == "?") b.advanceLexer()
    }

    private fun value(b: PsiBuilder, stops: Set<String>) {
        while (!b.eof() && b.tokenText !in stops && !isDefinitionStart(b)) {
            when (b.tokenText) {
                "[" -> group(b, "]")
                "{" -> group(b, "}")
                "(" -> group(b, ")")
                else -> b.advanceLexer()
            }
        }
    }

    private fun recoverMember(b: PsiBuilder) {
        if (!b.eof() && b.tokenText != ";" && b.tokenText != "}" && !isDefinitionStart(b)) {
            val error = b.mark()
            value(b, setOf(";", "}"))
            error.error("Unexpected token")
        }
    }

    private fun group(b: PsiBuilder, close: String, attributeNames: Boolean = false, globalValue: IElementType? = null) {
        val stack = ArrayDeque<String>()
        stack.addLast(close)
        var expectAttributeName = attributeNames
        var attributeName: String? = null
        var expectGlobalName = globalValue != null
        b.advanceLexer()
        while (!b.eof() && stack.isNotEmpty()) {
            ProgressManager.checkCanceled()
            val text = b.tokenText
            if (stack.size == 1 && expectGlobalName && isIdentifier(b)) {
                val name = b.mark()
                b.advanceLexer()
                name.done(globalValue!!)
                expectGlobalName = false
                continue
            }
            if (stack.size == 1) expectGlobalName = globalValue != null && text == ","
            if (stack.size == 1 && expectAttributeName && isIdentifier(b)) {
                attributeName = text
                val name = b.mark()
                b.advanceLexer()
                name.done(WebIDLStructure.EXTENDED_ATTRIBUTE_NAME)
                expectAttributeName = false
                continue
            }
            if (stack.size == 1 && text == "=" && attributeName in setOf("Exposed", "Global")) {
                globalNames(b, attributeName == "Exposed")
                attributeName = null
                continue
            }
            if (stack.size == 1 && text == "=" && attributeName == "PutForwards") {
                b.advanceLexer()
                if (isIdentifier(b)) {
                    val name = b.mark()
                    b.advanceLexer()
                    name.done(WebIDLStructure.FORWARDED_MEMBER_NAME)
                }
                attributeName = null
                continue
            }
            if (stack.size == 1 && text == "(" && attributeName == "Exposed") {
                // Blink's Exposed(Global Feature, ...) names globals in the first position of each pair.
                // Validation accepts this browser extension explicitly; feature identifiers are not global references.
                group(b, ")", globalValue = WebIDLStructure.EXPOSED_GLOBAL_NAME)
                attributeName = null
                continue
            }
            if (stack.size == 1) expectAttributeName = attributeNames && text == ","
            if (stack.size == 1 && text == ",") attributeName = null
            if (text == stack.last()) stack.removeLast()
            else if (text == "[" || text == "(" || text == "{") {
                if (stack.size >= 128) { b.error("Nesting too deep"); return }
                stack.addLast(when (text) { "[" -> "]"; "(" -> ")"; else -> "}" })
            } else if (text == ";" || isDefinitionStart(b)) {
                b.error("Expected '${stack.last()}'")
                return
            }
            b.advanceLexer()
        }
        if (stack.isNotEmpty()) b.error("Expected '${stack.last()}'")
    }

    private fun globalNames(b: PsiBuilder, exposed: Boolean) {
        b.advanceLexer() // '='
        val type = if (exposed) WebIDLStructure.EXPOSED_GLOBAL_NAME else WebIDLStructure.GLOBAL_NAME
        if (b.tokenText == "(") {
            group(b, ")", globalValue = type)
        } else if (isIdentifier(b) || (exposed && b.tokenText == "*")) {
            val name = b.mark()
            b.advanceLexer()
            name.done(type)
        }
    }

    private fun semicolon(b: PsiBuilder) {
        if (b.tokenText == ";") b.advanceLexer() else b.error("Expected ';'")
    }
    private fun expectIdentifier(b: PsiBuilder, role: IdentifierRole) {
        if (isIdentifier(b)) identifier(b, role) else b.error("Expected identifier")
    }
    private fun identifier(b: PsiBuilder, role: IdentifierRole) {
        val marker = b.mark()
        b.advanceLexer()
        marker.done(role.elementType)
    }
    private fun isIdentifier(b: PsiBuilder) = b.tokenType == token(WebIDLTokens.Identifier) || b.tokenType == token(WebIDLTokens.Constant)
    private fun isDefinitionStart(b: PsiBuilder) = b.tokenText in definitionKeywords &&
        b.lookAhead(1) in definitionFollowers

    companion object {
        private fun token(id: Int) = WebIDLElementTypes.tokenTypeMap.getValue(id)
        private val definitionKeywords = setOf("interface", "partial", "dictionary", "namespace", "enum", "typedef", "callback")
        private val definitionFollowers = setOf(WebIDLTokens.Identifier, WebIDLTokens.Constant,
            WebIDLTokens.Interface, WebIDLTokens.Mixin, WebIDLTokens.Dictionary, WebIDLTokens.Namespace).map(::token).toSet()
        private val modifiers = setOf("readonly", "static", "inherit", "required", "stringifier", "getter", "setter", "deleter")
        // WebKit uses object and record as unescaped argument names, beyond ArgumentNameKeyword.
        private val argumentKeywords = setOf("object", "record", "attribute", "callback", "const", "constructor", "deleter", "dictionary", "enum",
            "getter", "includes", "inherit", "interface", "iterable", "maplike", "mixin", "namespace", "partial", "readonly",
            "required", "setlike", "setter", "static", "stringifier", "typedef", "unrestricted")
        // Gecko's native string type has no IDL declaration. Keep it contextual rather than reserving the identifier.
        // https://firefox-source-docs.mozilla.org/dom/webIdlBindings/index.html#utf8string
        internal val browserBuiltinTypes = setOf("UTF8String")
        internal val builtinTypes = browserBuiltinTypes + setOf("any", "undefined", "void", "boolean", "byte", "octet", "bigint", "float", "double",
            "short", "long", "ByteString", "DOMString", "USVString", "object", "symbol", "ArrayBuffer", "SharedArrayBuffer",
            "DataView", "Int8Array", "Int16Array", "Int32Array", "Uint8Array", "Uint16Array", "Uint32Array", "Uint8ClampedArray",
            "BigInt64Array", "BigUint64Array", "Float16Array", "Float32Array", "Float64Array", "Promise", "record", "sequence",
            "async_sequence", "FrozenArray", "ObservableArray", "iterable", "async_iterable", "maplike", "setlike")
    }
}
