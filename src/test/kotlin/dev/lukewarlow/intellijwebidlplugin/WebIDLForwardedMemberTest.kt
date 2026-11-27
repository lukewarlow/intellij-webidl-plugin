package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.CodeInsightSettings
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLForwardedMemberTest : BasePlatformTestCase() {
    private fun forwards() = PsiTreeUtil.findChildrenOfType(myFixture.file, WebIDLForwardedMemberName::class.java)

    fun testNavigationAcrossTypedefsPartialsMixinsAndInheritance() {
        myFixture.addFileToProject("types.webidl", """
            interface Base { attribute DOMString inherited; };
            interface Target : Base { attribute DOMString own; static attribute long excluded; undefined method(); };
            partial interface Target { attribute long extra; };
            interface mixin Extra { attribute long mixed; };
            Target includes Extra;
            typedef Target Alias;
            typedef Alias Chained;
        """.trimIndent())
        myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Consumer {
                [PutForwards=own] readonly attribute Chained one;
                [PutForwards=extra] readonly attribute Target two;
                [PutForwards=inherited] readonly attribute Target three;
                [PutForwards=mixed] readonly attribute Alias four;
            };
        """.trimIndent())
        for (forward in forwards()) {
            val target = forward.reference.resolve() as WebIDLPsiIdentifier
            assertEquals(forward.text, target.text)
            assertEquals(IdentifierRole.ATTRIBUTE, target.role)
            assertSize(1, WebIDLDocumentationTargetProvider().documentationTargets(myFixture.file, forward.textOffset))
        }
    }

    fun testCompletionUsesOnlyTargetAttributesAndInserts() {
        myFixture.addFileToProject("target.webidl", """
            interface Target { attribute long count; attribute DOMString content; undefined copy(); static attribute long code; };
            interface Unrelated { attribute long completelyUnrelated; };
        """.trimIndent())
        val settings = CodeInsightSettings.getInstance()
        val old = settings.AUTOCOMPLETE_ON_CODE_COMPLETION
        settings.AUTOCOMPLETE_ON_CODE_COMPLETION = false
        try {
            myFixture.configureByText(WebIDLFileType.INSTANCE, "interface Consumer { [PutForwards=co<caret>] readonly attribute Target value; };")
            assertSameElements(myFixture.completeBasic()!!.map { it.lookupString }, "count", "content")
            myFixture.lookup.currentItem = myFixture.lookupElements!!.single { it.lookupString == "content" }
            myFixture.finishLookup('\n')
            assertTrue(myFixture.file.text.contains("PutForwards=content]"))
            myFixture.configureByText(WebIDLFileType.INSTANCE, "interface Consumer { [PutForwards=<caret>] readonly attribute Target value; };")
            assertSameElements(myFixture.completeBasic()!!.map { it.lookupString }, "count", "content")
        } finally { settings.AUTOCOMPLETE_ON_CODE_COMPLETION = old }
    }

    fun testUnresolvedMembersUseUnknownSymbolErrorsWithoutCascades() {
        myFixture.enableInspections(WebIDLReferenceInspection())
        myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Target { undefined method(); static attribute long staticValue; };
            interface Consumer {
                [PutForwards=missing] readonly attribute Target one;
                [PutForwards=method] readonly attribute Target two;
                [PutForwards=staticValue] readonly attribute Target three;
                [PutForwards=noCascade] readonly attribute Unknown four;
                [PutForwards=noGenericElement] readonly attribute sequence<Target> five;
            };
        """.trimIndent())
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description }
        assertSameElements(errors, "Cannot resolve forwarded attribute 'missing'.", "Cannot resolve forwarded attribute 'method'.",
            "Cannot resolve forwarded attribute 'staticValue'.", "Cannot resolve type 'Unknown'.")
    }

    fun testReferencesUpdateAfterEditsAndTerminateOnCycles() {
        val target = myFixture.addFileToProject("target.webidl", "interface Target { attribute long old; };")
        myFixture.configureByText(WebIDLFileType.INSTANCE, "interface Consumer { [PutForwards=old] readonly attribute Target value; };")
        assertNotNull(forwards().single().reference.resolve())
        val doc = PsiDocumentManager.getInstance(project).getDocument(target)!!
        WriteCommandAction.runWriteCommandAction(project) { doc.setText("interface Target : Target { attribute long changed; };") }
        PsiDocumentManager.getInstance(project).commitDocument(doc)
        assertNull(forwards().single().reference.resolve())
        assertSameElements(webIDLForwardingAttributes(forwards().single()).map { it.text }, "changed")
        myFixture.configureByText(WebIDLFileType.INSTANCE, "typedef B A; typedef A B; interface Consumer { [PutForwards=x] readonly attribute A value; };")
        assertNull(forwards().single().reference.resolve())
    }

    fun testLocalTargetsFindUsagesAndRenameOnlyRealForwardReferences() {
        myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Target { attribute long value; };
            interface Consumer { [PutForwards=value, Custom=value] readonly attribute Target target; };
        """.trimIndent())
        val target = forwards().single().reference.resolve() as WebIDLPsiIdentifier
        assertSize(1, myFixture.findUsages(target))
        myFixture.renameElement(target, "renamed")
        assertTrue(myFixture.file.text.contains("PutForwards=renamed, Custom=value"))
        assertEquals("renamed", forwards().single().reference.resolve()!!.text)
    }
}
