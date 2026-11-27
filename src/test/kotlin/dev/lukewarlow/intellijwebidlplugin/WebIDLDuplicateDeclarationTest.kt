package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLDuplicateDeclarationTest : BasePlatformTestCase() {
    override fun setUp() {
        super.setUp()
        myFixture.enableInspections(WebIDLDuplicateDeclarationInspection())
    }
    private fun errors(source: String): List<String> {
        myFixture.configureByText(WebIDLFileType.INSTANCE, source)
        return myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description.orEmpty() }
    }

    fun testPrimaryNamesConflictAcrossKindsButPartialsAreAllowed() {
        myFixture.addFileToProject("primary.webidl", "interface Shared {}; interface Good {};")
        assertSameElements(errors("dictionary Shared {}; partial interface Good {}; partial interface Good {};"), "Duplicate declaration 'Shared'.")
        assertSize(2, errors("typedef long Repeated; callback Repeated = undefined ();"))
    }

    fun testMembersAcrossPartialsAndKinds() {
        myFixture.addFileToProject("primary.webidl", """
            interface Example { attribute long value; const long COUNT = 1; undefined run(long value); };
            dictionary Options { long option; };
            namespace Tools { undefined work(); };
            interface mixin Extra { attribute long extra; };
        """.trimIndent())
        assertSameElements(errors("""
            partial interface Example { undefined value(); attribute long COUNT; undefined run(long renamed); };
            partial dictionary Options { DOMString option; };
            partial namespace Tools { undefined work(); };
            partial interface mixin Extra { attribute long extra; };
        """.trimIndent()), "Duplicate member 'value' in 'Example'.", "Duplicate member 'COUNT' in 'Example'.",
            "Duplicate member 'run' in 'Example'.", "Duplicate member 'option' in 'Options'.",
            "Duplicate member 'work' in 'Tools'.", "Duplicate member 'extra' in 'Extra'.")
    }

    fun testOverloadsStaticOperationsAndSeparateOwnersRemainValid() {
        assertEmpty(errors("""
            interface Example {
                undefined run();
                undefined run(long value);
                undefined run(DOMString value);
                undefined run(sequence<long> value);
                undefined run(long first, long second);
                static undefined run(long value);
            };
            interface Other { undefined run(long value); };
            partial interface Example { undefined run(boolean value); };
        """.trimIndent()))
        assertSize(2, errors("""
            interface Example {
                undefined run([Clamp] optional long first = 1);
                boolean run(optional long second = 2);
            };
        """.trimIndent()))
        assertSize(2, errors("""
            interface Example {
                [BrowserPayload=(static)] undefined run(long first);
                undefined run(long second);
            };
        """.trimIndent()))
    }

    fun testInheritedDictionaryNamesButInterfaceOverridesAreAllowed() {
        myFixture.addFileToProject("base.webidl", """
            dictionary Base { long inherited; };
            partial dictionary Base { long partial; };
            interface Parent { attribute long inherited; };
        """.trimIndent())
        assertSameElements(errors("""
            dictionary Child : Base { long inherited; long partial; };
            interface ChildInterface : Parent { attribute long inherited; };
        """.trimIndent()), "Duplicate member 'inherited' in 'Child'.", "Duplicate member 'partial' in 'Child'.")
    }

    fun testIncludedMixinsAndArgumentNames() {
        myFixture.addFileToProject("mixins.webidl", """
            interface mixin First { attribute long value; };
            interface mixin Second {};
            partial interface mixin Second { attribute long value; };
        """.trimIndent())
        assertSameElements(errors("""
            interface Consumer {};
            Consumer includes First;
            Consumer includes First;
            Consumer includes Second;
            interface Own { attribute long value; };
            Own includes First;
            callback Handler = undefined (long arg, DOMString arg);
        """.trimIndent()), "Conflicting included member 'value'.", "Duplicate member 'value' in 'Own'.",
            "Duplicate argument 'arg'.", "Duplicate argument 'arg'.")
    }

    fun testChecksUpdateAfterCrossFileEditsAndWaitDuringIndexing() {
        val other = myFixture.addFileToProject("other.webidl", "interface Example {};")
        assertSize(1, errors("interface Example {};"))
        val document = PsiDocumentManager.getInstance(project).getDocument(other)!!
        WriteCommandAction.runWriteCommandAction(project) { document.setText("interface Other {};") }
        PsiDocumentManager.getInstance(project).commitDocument(document)
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        com.intellij.testFramework.DumbModeTestUtils.runInDumbModeSynchronously(project) {
            val holder = com.intellij.codeInspection.ProblemsHolder(com.intellij.codeInspection.InspectionManager.getInstance(project), myFixture.file, true)
            assertSame(com.intellij.psi.PsiElementVisitor.EMPTY_VISITOR, WebIDLDuplicateDeclarationInspection().buildVisitor(holder, true))
        }
    }
}
