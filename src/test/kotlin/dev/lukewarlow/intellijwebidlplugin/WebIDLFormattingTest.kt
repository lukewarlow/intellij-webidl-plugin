package dev.lukewarlow.intellijwebidlplugin

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.TokenType
import com.intellij.psi.codeStyle.CodeStyleManager
import com.intellij.psi.codeStyle.CodeStyleSettings
import com.intellij.psi.codeStyle.CodeStyleSettingsManager
import com.intellij.psi.codeStyle.CommonCodeStyleSettings
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.io.File

class WebIDLFormattingTest : BasePlatformTestCase() {
    private lateinit var settings: CodeStyleSettings
    override fun setUp() {
        super.setUp()
        val manager = CodeStyleSettingsManager.getInstance(project)
        settings = manager.cloneSettings(CodeStyleSettingsManager.getSettings(project))
        manager.setTemporarySettings(settings)
        settings.getCommonSettings(WebIDLLanguage).apply {
            RIGHT_MARGIN = 120
            METHOD_PARAMETERS_WRAP = CommonCodeStyleSettings.WRAP_AS_NEEDED
            indentOptions!!.apply { INDENT_SIZE = 4; CONTINUATION_INDENT_SIZE = 8; USE_TAB_CHARACTER = false }
        }
    }

    override fun tearDown() {
        try { CodeStyleSettingsManager.getInstance(project).dropTemporarySettings() }
        finally { super.tearDown() }
    }

    private fun format(source: String): String {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, source)
        WriteCommandAction.runWriteCommandAction(project) { CodeStyleManager.getInstance(project).reformat(file) }
        return file.text
    }

    private fun tokens(source: String): List<String> {
        val lexer = WebIDLLexerProvider()
        lexer.start(source)
        val tokens = mutableListOf<String>()
        while (lexer.tokenType != null) {
            if (lexer.tokenType != TokenType.WHITE_SPACE) tokens.add(lexer.tokenText)
            lexer.advance()
        }
        return tokens
    }

    fun testSpacingAndBodyIndentation() {
        assertEquals("""
            [Exposed=(Window, Worker)]
            interface Example : Parent {
                const long FLAG = 1;
                readonly attribute sequence<DOMString> values;
                undefined run(optional (DOMString or long) value = 0, DOMString... rest);
            };
        """.trimIndent(), format("[Exposed = (Window,Worker)]interface Example:Parent{const long FLAG=1;readonly attribute sequence<DOMString>values;undefined run(optional (DOMString or long)value=0,DOMString...rest);};"))
    }

    fun testDictionariesEnumsNamespacesPartialsAndMixins() {
        assertEquals("""
            dictionary Options {
                required DOMString name;
                sequence<long> values = [];
            };
            enum Choice {
                "one",
                "two"
            };
            namespace Tools {
                undefined log(DOMString text);
            };
            interface mixin Extra {
                attribute boolean enabled;
            };
            partial interface Example {
                undefined more();
            };
            Example includes Extra;
        """.trimIndent(), format("dictionary Options{required DOMString name;sequence<long>values=[];};enum Choice{\"one\",\"two\"};namespace Tools{undefined log(DOMString text);};interface mixin Extra{attribute boolean enabled;};partial interface Example{undefined more();};Example includes Extra;"))
    }

    fun testInterfaceAttributeListsMoveAboveDefinitionsButMemberPlacementIsPreserved() {
        val formatted = format("""
            [Exposed=Window] interface SampleFeatureSet {             readonly setlike<DOMString>; };
            [SecureContext] partial interface Example {
                [SameObject] readonly attribute object inline;
                [CEReactions]
                attribute DOMString separate;
            };
            [Exposed=*] callback interface Listener { undefined handle(); };
            [SecureContext] interface mixin Extra {};
        """.trimIndent())
        assertEquals("""
            [Exposed=Window]
            interface SampleFeatureSet {
                readonly setlike<DOMString>;
            };
            [SecureContext]
            partial interface Example {
                [SameObject] readonly attribute object inline;
                [CEReactions]
                attribute DOMString separate;
            };
            [Exposed=*]
            callback interface Listener {
                undefined handle();
            };
            [SecureContext]
            interface mixin Extra {};
        """.trimIndent(), formatted)
        assertEquals(formatted, format(formatted))
    }

    fun testInterfaceAttributeBreaksAreRequiredEvenWhenKeepingLineBreaksIsDisabled() {
        settings.getCommonSettings(WebIDLLanguage).KEEP_LINE_BREAKS = false
        val formatted = format("""
            [Exposed=Window] /* definition note */ interface Example {
                [SameObject] readonly attribute object inline;
                [CEReactions]
                attribute DOMString separate;
                undefined run([Clamp] long value);
            };
        """.trimIndent())
        assertTrue(formatted, formatted.startsWith("[Exposed=Window]\n"))
        assertTrue(formatted, formatted.contains("[SameObject] readonly attribute object inline;"))
        assertTrue(formatted, formatted.contains("[CEReactions]\n    attribute DOMString separate;"))
        assertTrue(formatted, formatted.contains("run([Clamp] long value)"))
        assertEquals(formatted, format(formatted))
    }

    fun testCommentsStringsAndBrowserSyntaxArePreserved() {
        val source = """
            // Declaration comment
            [Exposed(Window Feature1,Worker Feature2),RuntimeEnabled=Feature,Custom=(Nested,[Flag],{Data})]
            interface Example{
            // Member comment
            [CEReactions=Needed,Reflect=class]attribute DOMString className; // trailing comment
            /* An inline comment */ undefined run(optional DOMString text="a  b, [] {} // literal");
            /* A multiline comment.
             * Keep its content and line breaks.
             */
            getter DOMString (unsigned long index);
            };
        """.trimIndent()
        val formatted = format(source)
        assertEquals(tokens(source), tokens(formatted))
        assertTrue(formatted.contains("; // trailing comment\n"))
        assertTrue(formatted.contains("[CEReactions=Needed, Reflect=class] attribute DOMString className;"))
        assertTrue(formatted.contains("getter DOMString (unsigned long index);"))
        assertEquals(formatted, format(formatted))
    }

    fun testWrappingArgumentsAttributesGenericsAndUnions() {
        settings.getCommonSettings(WebIDLLanguage).RIGHT_MARGIN = 65
        val sources = listOf(
            "interface Example { undefined run(DOMString firstArgument, DOMString secondArgument, DOMString thirdArgument); };",
            "[Exposed=Window, SecureContext, LegacyWindowAlias=LongExampleAlias, Serializable] interface Example {};",
            "typedef record<DOMString, sequence<FrozenArray<SomeExtremelyLongInterfaceName>>> LongRecord;",
            "typedef (FirstExtremelyLongInterfaceName or SecondExtremelyLongInterfaceName or DOMString) LongUnion;",
        )
        for (source in sources) {
            val formatted = format(source)
            assertEquals(tokens(source), tokens(formatted))
            assertTrue("Expected wrapped list in:\n$formatted", formatted.lines().any { it.startsWith("        ") })
            assertEquals(formatted, format(formatted))
        }
    }

    fun testCodeStyleIndentAndWrapSettings() {
        val common = settings.getCommonSettings(WebIDLLanguage)
        common.indentOptions!!.INDENT_SIZE = 2
        assertEquals("interface Example {\n  attribute long value;\n};", format("interface Example{attribute long value;};"))
        common.SPACE_AROUND_ASSIGNMENT_OPERATORS = false
        assertTrue(format("dictionary Options { long value = 1; };").contains("value=1;"))
        common.RIGHT_MARGIN = 40
        common.METHOD_PARAMETERS_WRAP = CommonCodeStyleSettings.DO_NOT_WRAP
        assertTrue(format("typedef (FirstLongType or SecondLongType or ThirdLongType) Value;").contains("(FirstLongType or SecondLongType or ThirdLongType)"))
    }

    fun testEnterIndentsMembersAndClosingBraces() {
        myFixture.configureByText(WebIDLFileType.INSTANCE, "interface Example {<caret>};")
        myFixture.performEditorAction("EditorEnter")
        myFixture.checkResult("interface Example {\n    <caret>\n};")
        myFixture.type("attribute long value;")
        myFixture.performEditorAction("EditorEnter")
        assertTrue(myFixture.editor.document.text.contains("    attribute long value;\n    "))
    }

    fun testEnterIndentsListContinuations() {
        myFixture.configureByText(WebIDLFileType.INSTANCE,
            "interface Example {\n    undefined run(DOMString first,<caret>DOMString second);\n};")
        myFixture.performEditorAction("EditorEnter")
        myFixture.checkResult("interface Example {\n    undefined run(DOMString first,\n            <caret>DOMString second);\n};")
    }

    fun testRepresentativeFixturesKeepAllTokensAndAreIdempotent() {
        for (fixture in File("src/test/testData/representative").walkTopDown().filter { it.extension in setOf("idl", "webidl") }) {
            val source = fixture.readText()
            val formatted = format(source)
            assertEquals(fixture.name, tokens(source), tokens(formatted))
            assertEquals(fixture.name, formatted, format(formatted))
        }
    }
}
