package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.project.DumbAware
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.TokenType

/** Validate known argument forms independently of error-tolerant parsing and name resolution. */
class WebIDLExtendedAttributeInspection : LocalInspectionTool(), DumbAware {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean) = object : PsiElementVisitor() {
        override fun visitElement(element: PsiElement) {
            val attribute = element as? WebIDLExtendedAttributeName ?: return
            val definition = WebIDLExtendedAttributes.definitions[attribute.text] ?: return
            val tokens = valueTokens(attribute) ?: return // Unfinished delimiters already have parser diagnostics.
            val form = classify(tokens)
            val detail = when {
                form !in definition.acceptedForms -> {
                    val examples = definition.acceptedForms.joinToString(" or ") { "[${attribute.text}${it.exampleSuffix}]" }
                    "Expected $examples."
                }
                attribute.text == "ReflectRange" && tokens.count { it.kind == WebIDLTokens.Integer } != 2 ->
                    "Expected exactly two integers, e.g. [ReflectRange=(0, 8)]."
                attribute.text == "Exposed" && form == WebIDLAttributeForm.ARG_LIST && !conditionalExposure(tokens) ->
                    "Expected global/feature pairs, e.g. [Exposed(Window Feature1, Worker Feature2)]."
                else -> return
            }
            holder.registerProblem(attribute, "Invalid form for [${attribute.text}]. $detail", ProblemHighlightType.GENERIC_ERROR)
        }
    }

    private data class ValueToken(val text: String, val kind: Int?) {
        // Browser attribute values can also use keyword spellings, e.g. Reflect=readonly.
        val identifier get() = text.matches(Regex("[_-]?[A-Za-z][0-9A-Za-z_-]*"))
    }

    private fun valueTokens(attribute: WebIDLExtendedAttributeName): List<ValueToken>? {
        val lexer = WebIDLLexerProvider()
        lexer.start(attribute.containingFile.viewProvider.contents, attribute.textRange.endOffset,
            attribute.parent.textRange.endOffset, 0)
        val result = mutableListOf<ValueToken>()
        val stack = ArrayDeque<String>()
        while (lexer.tokenType != null) {
            val type = lexer.tokenType
            val text = lexer.tokenText
            if (type != TokenType.WHITE_SPACE && !WebIDLParserDefinition.COMMENTS.contains(type)) {
                if (stack.isEmpty() && text in setOf(",", "]")) return result
                if (text == ";") return null
                if (type == WebIDLElementTypes.tokenTypeMap[WebIDLTokens.String] && !text.endsWith('"')) return null
                when (text) {
                    "(", "[", "{", "<" -> stack.addLast(when (text) { "(" -> ")"; "[" -> "]"; "{" -> "}"; else -> ">" })
                    ")", "]", "}", ">" -> if (stack.lastOrNull() == text) stack.removeLast() else return null
                }
                result.add(ValueToken(text, (type as? WebIDLTokenType)?.tokenId))
            }
            lexer.advance()
        }
        return null // The attribute list is still being typed, or parser recovery ended its owner.
    }

    private fun classify(tokens: List<ValueToken>): WebIDLAttributeForm? {
        if (tokens.isEmpty()) return WebIDLAttributeForm.NO_ARGS
        if (isGroup(tokens)) return WebIDLAttributeForm.ARG_LIST
        if (tokens.first().text != "=") return null
        val value = tokens.drop(1)
        if (value.size == 1) return when {
            value.single().kind == WebIDLTokens.String -> WebIDLAttributeForm.STRING
            value.single().kind == WebIDLTokens.Integer -> WebIDLAttributeForm.INTEGER
            value.single().kind == WebIDLTokens.Decimal -> WebIDLAttributeForm.DECIMAL
            value.single().text == "*" -> WebIDLAttributeForm.WILDCARD
            value.single().identifier -> WebIDLAttributeForm.IDENT
            else -> null
        }
        if (isGroup(value)) {
            val entries = value.drop(1).dropLast(1)
            if (entries.isEmpty() || entries.size % 2 == 0 ||
                entries.withIndex().any { (index, token) -> index % 2 == 1 && token.text != "," }) return null
            val values = entries.filterIndexed { index, _ -> index % 2 == 0 }
            return when {
                values.all { it.kind == WebIDLTokens.String } -> WebIDLAttributeForm.STRING_LIST
                values.all { it.kind == WebIDLTokens.Integer } -> WebIDLAttributeForm.INTEGER_LIST
                values.all { it.identifier } -> WebIDLAttributeForm.IDENT_LIST
                else -> null
            }
        }
        if (value.firstOrNull()?.identifier == true && isGroup(value.drop(1))) return WebIDLAttributeForm.NAMED_ARG_LIST
        return null
    }

    private fun isGroup(tokens: List<ValueToken>): Boolean {
        if (tokens.firstOrNull()?.text != "(" || tokens.lastOrNull()?.text != ")") return false
        var depth = 0
        for ((index, token) in tokens.withIndex()) {
            if (token.text == "(") depth++
            if (token.text == ")") depth--
            if (depth == 0 && index != tokens.lastIndex) return false
        }
        return depth == 0
    }

    private fun conditionalExposure(tokens: List<ValueToken>): Boolean {
        val arguments = tokens.drop(1).dropLast(1)
        return arguments.isNotEmpty() && arguments.size % 3 == 2 &&
            arguments.withIndex().all { (index, token) -> if (index % 3 == 2) token.text == "," else token.identifier }
    }
}
