package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.editor.impl.view.IterationState
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLHighlightingTest : BasePlatformTestCase() {
    private fun lexicalStyles(source: String): List<Pair<String, TextAttributesKey?>> {
        val highlighter = WebIDLSyntaxHighlighter()
        val lexer = highlighter.highlightingLexer
        lexer.start(source)
        return buildList {
            while (lexer.tokenType != null) {
                add(source.substring(lexer.tokenStart, lexer.tokenEnd) to
                    highlighter.getTokenHighlights(lexer.tokenType!!).singleOrNull())
                lexer.advance()
            }
        }
    }

    fun testNestedConstructorTypesAreNotKeywords() {
        val styles = lexicalStyles("constructor(optional (sequence<sequence<USVString>> or record<USVString, USVString> or USVString) init = \"\");")
        for ((text, key) in styles) {
            when (text) {
                "constructor", "optional", "or" -> assertSame(text, WebIDLSyntaxHighlightingColors.KEYWORD, key)
                "sequence", "record", "USVString" -> assertSame(text, WebIDLSyntaxHighlightingColors.TYPE, key)
                "<", ">" -> assertSame(text, WebIDLSyntaxHighlightingColors.GENERIC_BRACKETS, key)
                "init" -> assertSame(WebIDLSyntaxHighlightingColors.IDENTIFIER, key)
            }
        }
        assertSame(DefaultLanguageHighlighterColors.CLASS_NAME, WebIDLSyntaxHighlightingColors.TYPE.fallbackAttributeKey)
        assertSame(DefaultLanguageHighlighterColors.KEYWORD, WebIDLSyntaxHighlightingColors.PRIMITIVE_TYPE.fallbackAttributeKey)
    }

    fun testLiteralsAndUppercaseIdentifiers() {
        val styles = lexicalStyles("URL DOMSTRING defaultPort true false null 0 1.5 Infinity -Infinity NaN long ? * @")
            .filterNot { it.first.isBlank() }.toMap()
        for (name in listOf("URL", "DOMSTRING", "defaultPort")) {
            assertSame(name, WebIDLSyntaxHighlightingColors.IDENTIFIER, styles[name])
        }
        for (literal in listOf("true", "false", "null")) {
            assertSame(literal, WebIDLSyntaxHighlightingColors.LITERAL, styles[literal])
        }
        for (number in listOf("0", "1.5", "Infinity", "-Infinity", "NaN")) {
            assertSame(number, WebIDLSyntaxHighlightingColors.NUMBER, styles[number])
        }
        assertSame(WebIDLSyntaxHighlightingColors.PRIMITIVE_TYPE, styles["long"])
        assertSame(WebIDLSyntaxHighlightingColors.OPERATORS, styles["?"])
        assertSame(WebIDLSyntaxHighlightingColors.OPERATORS, styles["*"])
        assertSame(WebIDLSyntaxHighlightingColors.BAD_CHARACTER, styles["@"])
    }

    fun testSemanticStylesFollowRolesRatherThanSpelling() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Global=Window, Exposed=Window, BrowserExtra=Payload]
            interface URL {
                const long defaultPort = 1;
                attribute DOMString UPPERCASE;
                undefined run(object object, record<DOMString, long> record);
                UTF8String encode(UTF8String UTF8String);
            };
            dictionary Options { URL URL; };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val highlights = myFixture.doHighlighting(HighlightSeverity.INFORMATION)
            .filter { it.forcedTextAttributesKey?.externalName?.startsWith("WEBIDL_") == true }
        fun styledAs(key: TextAttributesKey) = highlights.filter { it.forcedTextAttributesKey == key }
            .map { file.text.substring(it.startOffset, it.endOffset) }
        assertSameElements(styledAs(WebIDLSyntaxHighlightingColors.TYPE), "URL", "UTF8String", "UTF8String", "Options", "URL")
        assertSameElements(styledAs(WebIDLSyntaxHighlightingColors.EXTENDED_ATTRIBUTE), "Global", "Exposed", "BrowserExtra")
        assertSameElements(styledAs(WebIDLSyntaxHighlightingColors.GLOBAL), "Window", "Window")
        assertSameElements(styledAs(WebIDLSyntaxHighlightingColors.CONSTANT), "defaultPort")
        assertSameElements(styledAs(WebIDLSyntaxHighlightingColors.FIELD), "UPPERCASE", "URL")
        assertSameElements(styledAs(WebIDLSyntaxHighlightingColors.OPERATION), "run", "encode")
        assertSameElements(styledAs(WebIDLSyntaxHighlightingColors.PARAMETER), "object", "record", "UTF8String")
        assertFalse(highlights.any { file.text.substring(it.startOffset, it.endOffset) == "Payload" })
    }

    fun testColourSettingsPreviewParsesAndIncludesSemanticStyles() {
        val page = WebIDLColorSettingsPage()
        val tags = page.additionalHighlightingTagToDescriptorMap!!
        val source = tags.keys.fold(page.demoText) { text, tag -> text.replace("<$tag>", "").replace("</$tag>", "") }
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, source)
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        for (tag in listOf("type", "field", "operation", "parameter", "constant", "extended_attribute", "global")) {
            assertTrue("Missing preview for $tag", page.demoText.contains("<$tag>"))
            assertTrue(page.attributeDescriptors.any { it.key == tags[tag] })
        }
    }

    fun testKeywordNamedArgumentUsesParameterColourInTheEditor() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE,
            "interface Example { undefined run(object object); };")
        myFixture.doHighlighting(HighlightSeverity.INFORMATION)
        val editor = myFixture.editor as EditorEx
        val offset = file.text.lastIndexOf("object")
        val state = IterationState(editor, offset, offset + 6, null, false, false, false, false)
        val expected = editor.colorsScheme.getAttributes(WebIDLSyntaxHighlightingColors.PARAMETER).foregroundColor
            ?: editor.colorsScheme.defaultForeground
        assertEquals(expected, state.mergedAttributes.foregroundColor)
    }
}
