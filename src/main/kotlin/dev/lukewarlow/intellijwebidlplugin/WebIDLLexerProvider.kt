package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lexer.LexerBase
import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/** Tokens always include their complete comment/string, so every token boundary is restartable. */
class WebIDLLexerProvider : LexerBase() {
    private var buffer: CharSequence = ""
    private var input: CharSequence = ""
    private var limit = 0
    private var start = 0
    private var end = 0
    private var type: IElementType? = null

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        this.buffer = buffer
        limit = endOffset
        input = object : CharSequence {
            override val length = endOffset
            override fun get(index: Int) = buffer[index]
            override fun subSequence(startIndex: Int, endIndex: Int) = buffer.subSequence(startIndex, endIndex)
        }
        end = startOffset
        advance()
    }

    override fun advance() {
        ProgressManager.checkCanceled()
        start = end
        if (start >= limit) { type = null; return }
        val c = buffer[start]
        end = start + 1
        fun has(s: String) = start + s.length <= limit && s.indices.all { buffer[start + it] == s[it] }
        fun scanWhile(predicate: (Char) -> Boolean) {
            while (end < limit && predicate(buffer[end])) {
                if (end and 1023 == 0) ProgressManager.checkCanceled()
                end++
            }
        }
        val id = when {
            c.isWhitespace() -> { scanWhile { it.isWhitespace() }; WebIDLTokens.Whitespace }
            has("//") -> { scanWhile { it != '\n' && it != '\r' }; WebIDLTokens.LineComment }
            has("/*") -> {
                end = start + 2
                while (end < limit) {
                    if (end and 1023 == 0) ProgressManager.checkCanceled()
                    if (buffer[end] == '*' && end + 1 < limit && buffer[end + 1] == '/') {
                        end += 2; break
                    }
                    end++
                }
                WebIDLTokens.BlockComment
            }
            c == '"' -> {
                scanWhile { it != '"' && it != '\n' && it != '\r' }
                if (end < limit && buffer[end] == '"') end++
                WebIDLTokens.String
            }
            has("...") -> { end = start + 3; WebIDLTokens.Variadic }
            c.isDigit() || (c == '-' || c == '.') && start + 1 < limit &&
                (buffer[start + 1].isDigit() || c == '-' && buffer[start + 1] == '.') -> {
                val match = NUMBER.matchAt(input, start)
                if (match == null) WebIDLTokens.ErrorChar else {
                    end = minOf(limit, match.range.last + 1)
                    if (match.value.contains('.') || !match.value.startsWith("0x", true) &&
                        match.value.contains('e', true)) WebIDLTokens.Decimal else WebIDLTokens.Integer
                }
            }
            c.isLetter() && c.code < 128 || c == '_' || c == '-' && start + 1 < limit && buffer[start + 1].isLetter() -> {
                scanWhile { it.code < 128 && (it.isLetterOrDigit() || it == '_' || it == '-') }
                val word = buffer.subSequence(start, end).toString()
                WebIDLTokens.literals[word] ?: if (word.any { it in 'A'..'Z' } && word.all { it in 'A'..'Z' || it.isDigit() || it == '_' || it == '-' })
                    WebIDLTokens.Constant else WebIDLTokens.Identifier
            }
            else -> WebIDLTokens.literals[c.toString()] ?: WebIDLTokens.ErrorChar
        }
        type = WebIDLElementTypes.tokenTypeMap.getValue(id)
    }

    override fun getTokenType() = type
    override fun getTokenStart() = start
    override fun getTokenEnd() = end
    override fun getState() = 0
    override fun getBufferSequence() = buffer
    override fun getBufferEnd() = limit

    companion object {
        private val NUMBER = Regex("-?(?:0[xX][0-9a-fA-F]+|(?:[0-9]+\\.[0-9]*|\\.[0-9]+|[0-9]+)(?:[eE][+-]?[0-9]+)?)")
    }
}

object WebIDLElementTypes {
    val tokenTypeMap: Map<Int, IElementType> = (1 until WebIDLTokens.names.size).associateWith {
        when (it) {
            WebIDLTokens.Whitespace -> TokenType.WHITE_SPACE
            WebIDLTokens.ErrorChar -> TokenType.BAD_CHARACTER
            else -> WebIDLTokenType(WebIDLTokens.names[it], it)
        }
    }
}
