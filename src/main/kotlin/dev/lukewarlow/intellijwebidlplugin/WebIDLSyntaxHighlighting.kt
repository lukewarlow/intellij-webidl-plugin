package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lexer.Lexer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.tree.IElementType

object WebIDLSyntaxHighlightingColors {
    val KEYWORD = TextAttributesKey.createTextAttributesKey("WEBIDL_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
    val TYPE = TextAttributesKey.createTextAttributesKey("WEBIDL_TYPE", DefaultLanguageHighlighterColors.CLASS_NAME)
    val PRIMITIVE_TYPE = TextAttributesKey.createTextAttributesKey("WEBIDL_PRIMITIVE_TYPE", DefaultLanguageHighlighterColors.KEYWORD)
    val EXTENDED_ATTRIBUTE = TextAttributesKey.createTextAttributesKey("WEBIDL_EXTENDED_ATTRIBUTE", DefaultLanguageHighlighterColors.METADATA)
    val FIELD = TextAttributesKey.createTextAttributesKey("WEBIDL_FIELD", DefaultLanguageHighlighterColors.INSTANCE_FIELD)
    val OPERATION = TextAttributesKey.createTextAttributesKey("WEBIDL_OPERATION", DefaultLanguageHighlighterColors.FUNCTION_DECLARATION)
    val PARAMETER = TextAttributesKey.createTextAttributesKey("WEBIDL_PARAMETER", DefaultLanguageHighlighterColors.PARAMETER)
    val GLOBAL = TextAttributesKey.createTextAttributesKey("WEBIDL_GLOBAL", DefaultLanguageHighlighterColors.CLASS_NAME)
    val LITERAL = TextAttributesKey.createTextAttributesKey("WEBIDL_LITERAL", DefaultLanguageHighlighterColors.KEYWORD)
    val GENERIC_BRACKETS = TextAttributesKey.createTextAttributesKey("WEBIDL_GENERIC_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS)
    val BAD_CHARACTER = TextAttributesKey.createTextAttributesKey("WEBIDL_BAD_CHARACTER", HighlighterColors.BAD_CHARACTER)
    val IDENTIFIER = TextAttributesKey.createTextAttributesKey("WEBIDL_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER)
    val STRING = TextAttributesKey.createTextAttributesKey("WEBIDL_STRING", DefaultLanguageHighlighterColors.STRING)
    val NUMBER = TextAttributesKey.createTextAttributesKey("WEBIDL_NUMBER", DefaultLanguageHighlighterColors.NUMBER)
    val LINE_COMMENT = TextAttributesKey.createTextAttributesKey("WEBIDL_LINE_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)
    val BLOCK_COMMENT = TextAttributesKey.createTextAttributesKey("WEBIDL_BLOCK_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT)
    val BRACES = TextAttributesKey.createTextAttributesKey("WEBIDL_BRACES", DefaultLanguageHighlighterColors.BRACES)
    val BRACKETS = TextAttributesKey.createTextAttributesKey("WEBIDL_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS)
    val PARENTHESES = TextAttributesKey.createTextAttributesKey("WEBIDL_PARENTHESES", DefaultLanguageHighlighterColors.PARENTHESES)
    val SEMICOLON = TextAttributesKey.createTextAttributesKey("WEBIDL_SEMICOLON", DefaultLanguageHighlighterColors.SEMICOLON)
    val OPERATORS = TextAttributesKey.createTextAttributesKey("WEBIDL_OPERATORS", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val COMMA = TextAttributesKey.createTextAttributesKey("WEBIDL_COMMA", DefaultLanguageHighlighterColors.COMMA)
    val COLON = TextAttributesKey.createTextAttributesKey("WEBIDL_COLON", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val CONSTANT = TextAttributesKey.createTextAttributesKey("WEBIDL_CONSTANT", DefaultLanguageHighlighterColors.CONSTANT)
}

class WebIDLSyntaxHighlighter : SyntaxHighlighterBase() {
    val keywordTokenTypes: Set<IElementType> = setOf(
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Interface],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Partial],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Mixin],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Callback],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Dictionary],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Typedef],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Namespace],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Enum],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Includes],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Or],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Unsigned],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Unrestricted],

        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Attribute],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Const],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Readonly],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Static],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Required],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Optional],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Stringifier],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Getter],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Setter],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Deleter],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Constructor],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Inherit],

        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Maplike],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Setlike],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Iterable],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.AsyncIterable],
    ).filterNotNull().toSet()

    val primitiveTypeTokenTypes: Set<IElementType> = setOf(
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Object],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Symbol],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Any],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Void],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Undefined],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Boolean],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Byte],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Octet],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Bigint],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Float],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Double],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Short],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Long],
    ).filterNotNull().toSet()

    val typeTokenTypes: Set<IElementType> = setOf(
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.FrozenArray],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.ObservableArray],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Promise],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Record],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Sequence],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.AsyncSequence],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.ByteString],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.DOMString],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.USVString],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.ArrayBuffer],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.SharedArrayBuffer],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.DataView],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Int8Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Int16Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Int32Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Uint8Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Uint16Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Uint32Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Uint8ClampedArray],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.BigInt64Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.BigUint64Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Float16Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Float32Array],
        WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Float64Array],
    ).filterNotNull().toSet()

    override fun getHighlightingLexer(): Lexer = WebIDLLexerProvider()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> {
        return when (tokenType) {
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Identifier],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Constant] -> arrayOf(WebIDLSyntaxHighlightingColors.IDENTIFIER)
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Quote],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.String] -> arrayOf(WebIDLSyntaxHighlightingColors.STRING)
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Integer],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Decimal],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Infinity],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.NegativeInfinity],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.NaN] -> arrayOf(WebIDLSyntaxHighlightingColors.NUMBER)
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.True],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.False],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Null] -> arrayOf(WebIDLSyntaxHighlightingColors.LITERAL)

            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LineComment] -> arrayOf(WebIDLSyntaxHighlightingColors.LINE_COMMENT)
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.BlockComment] -> arrayOf(WebIDLSyntaxHighlightingColors.BLOCK_COMMENT)

            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LBrace],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.RBrace] -> arrayOf(WebIDLSyntaxHighlightingColors.BRACES)

            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LBracket],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.RBracket] -> arrayOf(WebIDLSyntaxHighlightingColors.BRACKETS)

            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LGeneric],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.RGeneric] -> arrayOf(WebIDLSyntaxHighlightingColors.GENERIC_BRACKETS)
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Question],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Variadic],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Equal],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Star],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Minus],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Dot] -> arrayOf(WebIDLSyntaxHighlightingColors.OPERATORS)

            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LParen],
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.RParen] -> arrayOf(WebIDLSyntaxHighlightingColors.PARENTHESES)

            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Semicolon] -> arrayOf(WebIDLSyntaxHighlightingColors.SEMICOLON)
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Comma] -> arrayOf(WebIDLSyntaxHighlightingColors.COMMA)
            WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Colon] -> arrayOf(WebIDLSyntaxHighlightingColors.COLON)

            in keywordTokenTypes -> arrayOf(WebIDLSyntaxHighlightingColors.KEYWORD)
            in primitiveTypeTokenTypes -> arrayOf(WebIDLSyntaxHighlightingColors.PRIMITIVE_TYPE)
            in typeTokenTypes -> arrayOf(WebIDLSyntaxHighlightingColors.TYPE)
            com.intellij.psi.TokenType.BAD_CHARACTER -> arrayOf(WebIDLSyntaxHighlightingColors.BAD_CHARACTER)

            else -> emptyArray()
        }
    }
}

class WebIDLSyntaxHighlighterFactory : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?) =
        WebIDLSyntaxHighlighter()
}
