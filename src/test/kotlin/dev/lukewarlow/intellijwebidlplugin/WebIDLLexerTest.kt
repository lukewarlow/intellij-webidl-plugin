package dev.lukewarlow.intellijwebidlplugin

import org.junit.Assert.*
import org.junit.Test

class WebIDLLexerTest {
    @Test fun coversUtf16AndRestartsAtEveryToken() {
        val text = "// 😀\r\n[Exposed=Window] interface URL { attribute DOMString _value; }; /* 😀 unfinished"
        val lexer = WebIDLLexerProvider()
        lexer.start(text)
        var offset = 0
        while (lexer.tokenType != null) {
            assertEquals(offset, lexer.tokenStart)
            assertTrue(lexer.tokenEnd > offset)
            val restarted = WebIDLLexerProvider()
            restarted.start(text, offset, text.length, lexer.state)
            assertSame(lexer.tokenType, restarted.tokenType)
            assertEquals(lexer.tokenEnd, restarted.tokenEnd)
            offset = lexer.tokenEnd
            lexer.advance()
        }
        assertEquals(text.length, offset)
    }

    @Test fun respectsRequestedEndOffset() {
        val text = "prefix interface URL {}; suffix"
        val lexer = WebIDLLexerProvider()
        lexer.start(text, 7, 24, 0)
        while (lexer.tokenType != null) {
            assertTrue(lexer.tokenStart >= 7)
            assertTrue(lexer.tokenEnd <= 24)
            lexer.advance()
        }
        assertEquals(24, lexer.bufferEnd)
        assertEquals(24, lexer.tokenStart)
        assertEquals(24, lexer.tokenEnd)
    }

    @Test fun incompleteTokensAndInvalidCharactersAlwaysAdvance() {
        for (text in listOf("/*", "\"", "\"incomplete", "@😀", "...", "-0.5e+2", "0xFF", "async iterable<DOMString>")) {
            val lexer = WebIDLLexerProvider()
            lexer.start(text)
            var covered = 0
            while (lexer.tokenType != null) {
                assertEquals(covered, lexer.tokenStart)
                assertTrue(lexer.tokenEnd > covered)
                covered = lexer.tokenEnd
                lexer.advance()
            }
            assertEquals(text.length, covered)
        }
    }
    @Test fun truncatedNumbersDoNotReadBeyondEndOffset() {
        val lexer = WebIDLLexerProvider()
        lexer.start("123.5", 0, 3, 0)
        assertSame(WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Integer], lexer.tokenType)
        assertEquals(3, lexer.tokenEnd)
    }

}
