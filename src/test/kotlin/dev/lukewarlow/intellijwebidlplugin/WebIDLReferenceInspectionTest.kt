package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.colors.CodeInsightColors
import com.intellij.psi.PsiDocumentManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLReferenceInspectionTest : BasePlatformTestCase() {
    override fun setUp() {
        super.setUp()
        myFixture.enableInspections(WebIDLReferenceInspection(), WebIDLCyclicDefinitionInspection())
    }

    private fun errors(source: String): List<String> {
        myFixture.configureByText(WebIDLFileType.INSTANCE, source)
        return currentErrors()
    }

    private fun currentErrors() = myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description.orEmpty() }

    fun testUnknownSymbolsUseUnresolvedReferenceStylingButRemainErrors() {
        myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Exposed=MissingGlobal] interface HTMLElement : Element {
                attribute MissingType value;
            };
            partial dictionary MissingPrimary {};
            MissingInterface includes MissingMixin;
            dictionary Options {};
            interface Invalid : Options {};
            interface Cyclic : Cyclic {};
        """.trimIndent())
        val highlights = myFixture.doHighlighting(HighlightSeverity.ERROR)
        assertSize(8, highlights)
        for (highlight in highlights) {
            assertEquals(HighlightSeverity.ERROR, highlight.severity)
            val expected = if (highlight.description!!.startsWith("Cannot resolve"))
                CodeInsightColors.WRONG_REFERENCES_ATTRIBUTES else CodeInsightColors.ERRORS_ATTRIBUTES
            assertEquals(highlight.description, expected, highlight.forcedTextAttributesKey ?: highlight.type.attributesKey)
        }
    }

    fun testUnresolvedTypesInEveryReferencePositionAreErrors() {
        val result = errors("""
            interface Example : MissingParent {
                attribute MissingAttribute value;
                MissingReturn run(MissingArgument value, sequence<MissingNested> nested);
            };
            dictionary Options : MissingDictionary { MissingMember value; };
            typedef sequence<MissingAlias> Alias;
            callback Handler = MissingCallbackReturn (MissingCallbackArgument value);
        """.trimIndent())
        assertSize(10, result)
        assertTrue(result.all { it.startsWith("Cannot resolve") })
        for (name in listOf("MissingParent", "MissingAttribute", "MissingReturn", "MissingArgument", "MissingNested",
            "MissingDictionary", "MissingMember", "MissingAlias", "MissingCallbackReturn", "MissingCallbackArgument")) {
            assertTrue("Missing error for $name: $result", result.any { it.contains("'$name'") })
        }
    }

    fun testMissingPrimariesAndIncludesTargets() {
        val result = errors("""
            partial interface MissingInterface {};
            partial dictionary MissingDictionary {};
            partial interface mixin MissingMixin {};
            partial namespace MissingNamespace {};
            MissingLeft includes MissingRight;
        """.trimIndent())
        assertSize(6, result)
        assertTrue(result.any { it == "Cannot resolve primary interface 'MissingInterface'." })
        assertTrue(result.any { it == "Cannot resolve primary dictionary 'MissingDictionary'." })
        assertTrue(result.any { it == "Cannot resolve primary mixin 'MissingMixin'." })
        assertTrue(result.any { it == "Cannot resolve primary namespace 'MissingNamespace'." })
        assertTrue(result.any { it.contains("interface in includes statement 'MissingLeft'") })
        assertTrue(result.any { it.contains("mixin in includes statement 'MissingRight'") })
    }

    fun testWrongDeclarationKindsAreErrorsAndCannotBeResolvedAsTypes() {
        myFixture.addFileToProject("declarations.webidl", """
            interface Plain {};
            dictionary Options {};
            namespace Tools {};
            interface mixin Extra {};
        """.trimIndent())
        val result = errors("""
            interface BadInterface : Options {};
            dictionary BadDictionary : Plain {};
            partial interface Tools {};
            Plain includes Options;
            Tools includes Extra;
            interface Uses { attribute Tools namespaceValue; attribute Extra mixinValue; };
        """.trimIndent())
        assertSize(7, result)
        assertTrue(result.all { it.startsWith("Invalid ") })
        val references = com.intellij.psi.util.PsiTreeUtil.findChildrenOfType(myFixture.file, WebIDLPsiIdentifier::class.java)
            .filter { it.role == IdentifierRole.TYPE_REFERENCE }
        assertTrue(references.all { it.reference!!.resolve() == null })
    }

    fun testValidCrossFileDefinitionsAndRecursiveMembers() {
        myFixture.addFileToProject("base.webidl", """
            interface Base {};
            dictionary BaseOptions {};
            interface mixin Extra {};
            namespace Tools {};
            enum Choice { "one" };
            callback Handler = undefined ();
            callback interface Listener { undefined handle(); };
            typedef long Count;
        """.trimIndent())
        assertEmpty(errors("""
            interface Node : Base {
                attribute Node? parent;
                undefined run(Handler handler, Listener listener, Choice choice, Count count);
            };
            dictionary Options : BaseOptions { Options? child; sequence<Node> nodes; };
            partial interface Node {};
            partial dictionary Options {};
            partial interface mixin Extra {};
            partial namespace Tools {};
            Node includes Extra;
        """.trimIndent()))
    }

    fun testExposedGlobalsIncludingSharedNamesAndBlinkFeatureFlags() {
        myFixture.addFileToProject("globals.webidl", """
            [Global=Window] interface BrowserWindow {};
            [Global=(Worker, DedicatedWorker)] interface DedicatedScope {};
            [Global=(Worker, SharedWorker)] interface SharedScope {};
        """.trimIndent())
        assertEmpty(errors("""
            [Exposed=Window] interface One {};
            [Exposed=(Window, Worker)] interface Two {};
            [Exposed(Window UnknownFeature, Worker AnotherFeature)] interface Three {};
            [Exposed=*] interface All {};
            [Global=Local, Exposed=Local] interface LocalScope {};
        """.trimIndent()))
        assertSameElements(errors("[Exposed=(Window, Missing)] interface Example {};"), "Cannot resolve global name 'Missing'.")
        assertSameElements(errors("[Exposed(Unknown Feature)] interface Example {};"), "Cannot resolve global name 'Unknown'.")
    }

    fun testNoGeneratedDefinitionExceptionsOrMemberNameErrors() {
        assertSameElements(errors("""
            interface Example : InternalSettingsGenerated {
                attribute CSSStyleProperties style;
                const long UnresolvedConstantName = 0;
                undefined UnresolvedOperationName(long UnresolvedArgumentName);
            };
            dictionary Options { long UnresolvedMemberName; };
        """.trimIndent()), "Cannot resolve parent interface 'InternalSettingsGenerated'.", "Cannot resolve type 'CSSStyleProperties'.")
        assertEmpty(errors("[Exposed=*] interface Example {};"))
    }

    fun testCrossFileInheritanceCyclesAndNonCyclicDescendants() {
        val a = myFixture.addFileToProject("a.webidl", "interface A : B {};")
        val b = myFixture.addFileToProject("b.webidl", "interface B : C {};")
        val c = myFixture.addFileToProject("c.webidl", "interface C : A {};")
        for ((file, name) in listOf(a to "A", b to "B", c to "C")) {
            myFixture.configureFromExistingVirtualFile(file.virtualFile)
            assertSameElements(currentErrors(), "Cyclic interface inheritance involving '$name'.")
        }
        assertEmpty(errors("interface Descendant : A {};"))
    }

    fun testSelfCyclesDictionaryCyclesAndTypedefsThroughUnionsAndGenerics() {
        val result = errors("""
            interface Self : Self {};
            dictionary First : Second {};
            dictionary Second : First {};
            typedef SelfAlias SelfAlias;
            typedef (B or C) A;
            typedef sequence<A> B;
            typedef long C;
        """.trimIndent())
        assertSameElements(result, "Cyclic interface inheritance involving 'Self'.",
            "Cyclic dictionary inheritance involving 'First'.", "Cyclic dictionary inheritance involving 'Second'.",
            "Cyclic typedef definition involving 'SelfAlias'.", "Cyclic typedef definition involving 'A'.", "Cyclic typedef definition involving 'B'.")
    }

    fun testTypedefCyclesAcrossFilesAndSharedAcyclicDependencies() {
        val a = myFixture.addFileToProject("a.webidl", "typedef sequence<B> A;")
        myFixture.addFileToProject("b.webidl", "typedef (A or DOMString) B;")
        myFixture.configureFromExistingVirtualFile(a.virtualFile)
        assertSameElements(currentErrors(), "Cyclic typedef definition involving 'A'.")
        assertEmpty(errors("""
            typedef long Leaf;
            typedef sequence<Leaf> Left;
            typedef FrozenArray<Leaf> Right;
            typedef (Left or Right) Root;
        """.trimIndent()))
    }

    fun testDiagnosticsUpdateWhenAnotherFileChanges() {
        val target = myFixture.addFileToProject("target.webidl", "interface Other {};")
        myFixture.configureByText(WebIDLFileType.INSTANCE, "interface Example : Target {};")
        assertSameElements(currentErrors(), "Cannot resolve parent interface 'Target'.")
        val document = PsiDocumentManager.getInstance(project).getDocument(target)!!
        fun update(source: String) {
            WriteCommandAction.runWriteCommandAction(project) { document.setText(source) }
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }
        update("interface Target {};")
        assertEmpty(currentErrors())
        update("dictionary Target {};")
        assertSameElements(currentErrors(), "Invalid parent interface 'Target': found dictionary.")
        update("interface Target : Example {};")
        assertSameElements(currentErrors(), "Cyclic interface inheritance involving 'Example'.")
        update("interface Target {};")
        assertEmpty(currentErrors())
    }
}
