package dev.lukewarlow.intellijwebidlplugin

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiFile
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.psi.tree.IElementType
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLEditorTest : BasePlatformTestCase() {
    private fun parse(text: String) = myFixture.configureByText(WebIDLFileType.INSTANCE, text)
    private fun identifiers(file: PsiFile) = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
    private fun errors(file: PsiFile) = PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java)

    fun testDefinitionsAndFolding() {
        val file = parse("""
            [Exposed=(Window,Worker)] interface URL : EventTarget {
                readonly attribute DOMString href;
                undefined run(optional (DOMString or long) value);
                async_iterable<DOMString>;
            };
            interface mixin Extra { attribute long count; };
            partial interface URL { attribute long other; };
            dictionary Options : BaseOptions { long count = 1; };
            partial dictionary Options { DOMString value; };
            namespace Tools { undefined run(); };
            partial namespace Tools {};
            callback Handler = undefined (URL value);
            callback interface Listener { undefined handleEvent(); };
            typedef sequence<URL> URLs;
            enum Choice { "a", "b", };
            URL includes Extra;
        """.trimIndent())
        assertEmpty(errors(file))
        val ids = identifiers(file)
        assertTrue(ids.any { it.text == "URL" && it.role == IdentifierRole.INTERFACE })
        assertTrue(ids.any { it.text == "EventTarget" && it.role == IdentifierRole.INTERFACE_PARENT })
        assertTrue(ids.any { it.text == "URLs" && it.role == IdentifierRole.TYPEDEF })
        assertTrue(ids.any { it.text == "Extra" && it.role == IdentifierRole.INCLUDES_MIXIN })
        assertTrue(ids.any { it.text == "href" && it.role == IdentifierRole.ATTRIBUTE })
        val document = PsiDocumentManager.getInstance(project).getDocument(file)!!
        assertTrue(WebIDLFoldingBuilder().buildFoldRegions(file, document, false).size >= 8)
    }

    fun testRepeatedEditsDoNotRegisterElementTypes() {
        identifiers(parse("interface Initial { attribute long value; };"))
        val before = IElementType.enumerate { true }.size
        repeat(300) { index ->
            val file = parse("interface Example$index : Base { attribute long value; }; ")
            assertEquals(3, identifiers(file).size)
        }
        assertEquals(before, IElementType.enumerate { true }.size)
    }

    fun testTypingAndDeletingEveryPrefix() {
        val source = "[Exposed=Window] interface Example : Parent { readonly attribute DOMString value; undefined run(optional sequence<Example> values = []); };"
        val file = parse("")
        val document = myFixture.editor.document
        for (length in 0..source.length) {
            WriteCommandAction.runWriteCommandAction(project) { document.setText(source.take(length)) }
            PsiDocumentManager.getInstance(project).commitDocument(document)
            assertEquals(source.take(length), file.node.text)
            identifiers(file)
        }
        for (length in source.length downTo 0) {
            WriteCommandAction.runWriteCommandAction(project) { document.setText(source.take(length)) }
            PsiDocumentManager.getInstance(project).commitDocument(document)
            assertEquals(source.take(length), file.node.text)
        }
        WriteCommandAction.runWriteCommandAction(project) { document.setText(source) }
        myFixture.editor.caretModel.moveToOffset(document.textLength)
        myFixture.type(" ")
        assertEquals(source + " ", document.text)
    }

    fun testIncompleteDefinitionRecoversAtNextDeclaration() {
        val file = parse("interface Broken { attribute long value\ninterface Good {};")
        assertNotEmpty(errors(file))
        assertTrue(identifiers(file).any { it.text == "Good" && it.role == IdentifierRole.INTERFACE })
    }

    fun testFindUsagesAndRenameAcrossFiles() {
        val parent = myFixture.addFileToProject("parent.webidl", "interface Parent {};")
        val child = myFixture.addFileToProject("child.webidl", "interface Child : Parent {};")
        val partial = myFixture.addFileToProject("partial.idl", "partial interface Parent {};")
        val unrelated = myFixture.addFileToProject("unrelated.webidl", "interface Other {};")
        val target = identifiers(parent).single()
        val reference = identifiers(child).single { it.role == IdentifierRole.INTERFACE_PARENT }
        assertEquals(target, reference.reference!!.resolve())
        assertSize(2, ReferencesSearch.search(target).findAll())
        myFixture.configureFromExistingVirtualFile(parent.virtualFile)
        myFixture.renameElement(target, "Renamed")
        assertEquals("interface Child : Renamed {};", child.text)
        assertEquals("partial interface Renamed {};", partial.text)
        assertEquals("interface Other {};", unrelated.text)
    }

    fun testCompletionInsideUnfinishedBody() {
        parse("interface Example { read<caret>")
        val variants = myFixture.completeBasic()
        assertTrue(variants?.any { it.lookupString == "readonly" } == true || myFixture.editor.document.text.contains("readonly"))
    }

    fun testIndexExcludesCommentsAndStrings() {
        val keys = WebIDLSymbolIndex.indexText("// Hidden\n/* AlsoHidden */ interface URL {}; enum Values { \"NotASymbol\" };")
        assertTrue("URL" in keys)
        assertFalse("Hidden" in keys || "AlsoHidden" in keys || "NotASymbol" in keys)
    }

    fun testPreprocessorDirectivesAreErrorsAndRecoverAtNextDefinition() {
        for (directive in listOf("#import \"Other.idl\"", "#include <Other.idl>")) {
            val text = "$directive\ninterface Example {};"
            val file = parse(text)
            assertEquals(text, file.text)
            assertNotEmpty(errors(file))
            assertTrue(identifiers(file).any { it.text == "Example" && it.role == IdentifierRole.INTERFACE })
        }
    }

    fun testLargeFile() {
        val file = parse((1..3000).joinToString("\n") { "interface Example$it { attribute long value; };" })
        assertEmpty(errors(file))
        assertSize(6000, identifiers(file))
    }
    fun testTypeRenameDoesNotRenameArgumentsOrDictionaryMembers() {
        val declaration = myFixture.addFileToProject("type.webidl", "interface Value {};")
        val uses = myFixture.addFileToProject("uses.webidl", """
            interface Uses {
                attribute Value data;
                undefined run(Value Value, optional sequence<Value> values);
                readonly maplike<Value, Value>;
            };
            dictionary Options { Value Value; };
            typedef (Value or DOMString) ValueAlias;
        """.trimIndent())
        assertEmpty(errors(uses))
        val target = identifiers(declaration).single()
        assertSize(7, ReferencesSearch.search(target).findAll())
        myFixture.configureFromExistingVirtualFile(declaration.virtualFile)
        myFixture.renameElement(target, "NewValue")
        assertTrue(uses.text.contains("run(NewValue Value,"))
        assertTrue(uses.text.contains("dictionary Options { NewValue Value; }"))
        assertTrue(uses.text.contains("maplike<NewValue, NewValue>"))
    }

    fun testIndexTracksCommittedUnsavedEdits() {
        val parent = myFixture.addFileToProject("parent.webidl", "interface Parent {};")
        val child = myFixture.addFileToProject("child.webidl", "interface Child : Parent {};")
        fun resolve() = identifiers(child).single { it.role == IdentifierRole.INTERFACE_PARENT }.reference!!.resolve()
        assertEquals(identifiers(parent).single(), resolve())
        val document = PsiDocumentManager.getInstance(project).getDocument(parent)!!
        WriteCommandAction.runWriteCommandAction(project) { document.setText("interface Different {};") }
        PsiDocumentManager.getInstance(project).commitDocument(document)
        assertNull(resolve())
        WriteCommandAction.runWriteCommandAction(project) { document.setText("interface Parent {};") }
        PsiDocumentManager.getInstance(project).commitDocument(document)
        assertEquals(identifiers(parent).single(), resolve())
    }

    fun testMalformedInputsAlwaysPreserveText() {
        val random = java.util.Random(42)
        val fragments = listOf("interface", "dictionary", "callback", "partial", "Value", "attribute", "long",
            "[", "]", "(", ")", "{", "}", "<", ">", ";", "=", "or", "optional", "/*", "\"", "\n")
        repeat(200) {
            val text = (1..40).joinToString(" ") { fragments[random.nextInt(fragments.size)] }
            assertEquals(text, parse(text).node.text)
        }
    }

    fun testIncrementalHighlighterMatchesFreshLexerAfterEdits() {
        parse("interface Example { /* comment 😀 */ attribute DOMString value; }; ")
        val editor = myFixture.editor
        val document = editor.document
        val random = java.util.Random(73)
        val fragments = listOf("/", "*", "\"", "\n", "a", "😀", " ")
        repeat(150) {
            val offset = random.nextInt(document.textLength + 1)
            WriteCommandAction.runWriteCommandAction(project) {
                if (random.nextBoolean() && offset < document.textLength) document.deleteString(offset, offset + 1)
                else document.insertString(offset, fragments[random.nextInt(fragments.size)])
            }
            val lexer = WebIDLLexerProvider()
            lexer.start(document.charsSequence)
            val iterator = editor.highlighter.createIterator(0)
            while (lexer.tokenType != null) {
                assertFalse(iterator.atEnd())
                assertEquals(lexer.tokenStart, iterator.start)
                assertEquals(lexer.tokenEnd, iterator.end)
                assertSame(lexer.tokenType, iterator.tokenType)
                lexer.advance()
                iterator.advance()
            }
            assertTrue(iterator.atEnd())
        }
    }

    fun testQuoteAutoClosingWhileTyping() {
        parse("enum Choice { <caret> };")
        myFixture.type("\"")
        assertTrue(myFixture.editor.document.text.contains("\"\""))
        myFixture.type("value\"")
        assertEquals("enum Choice { \"value\" };", myFixture.editor.document.text)
    }

    fun testInheritanceGutterMarkersOnLeaves() {
        val parent = myFixture.addFileToProject("parent.webidl", "interface Parent {};")
        val child = myFixture.addFileToProject("child.webidl", "interface Child : Parent {};")
        val provider = WebIDLLineMarkerProvider()
        for (id in listOf(identifiers(parent).single(), identifiers(child).single { it.role == IdentifierRole.INTERFACE_PARENT })) {
            val markers = mutableListOf<com.intellij.codeInsight.daemon.LineMarkerInfo<*>>()
            provider.collectSlowLineMarkers(listOf(id.firstChild), markers)
            assertSize(1, markers)
        }
    }

}
