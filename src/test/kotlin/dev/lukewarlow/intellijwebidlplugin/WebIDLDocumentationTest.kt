package dev.lukewarlow.intellijwebidlplugin

import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLDocumentationTest : BasePlatformTestCase() {
    fun testDeclarationAndReferenceDocumentationTargets() {
        myFixture.addFileToProject("node.webidl", "/** A node <with> children. */\ninterface Node {};")
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            // An example API.
            interface Example {
                /** Returns a child. */
                Node child(optional sequence<Node> nodes = []);
            };
        """.trimIndent())
        val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
        val operation = ids.single { it.role == IdentifierRole.OPERATION }
        val html = webIDLDeclarationDocumentation(operation)
        assertTrue(html, html.contains("Node child(optional sequence&lt;Node&gt; nodes = [])"))
        assertTrue(html, html.contains("Returns a child."))
        assertTrue(html, html.contains("Example —"))
        val argument = ids.single { it.role == IdentifierRole.ARGUMENT }
        assertTrue(webIDLDeclarationDocumentation(argument).contains("optional sequence&lt;Node&gt; nodes = []"))
        val provider = WebIDLDocumentationTargetProvider()
        for (id in ids) assertSize(1, provider.documentationTargets(file, id.textOffset))
        val target = provider.documentationTargets(file, operation.textOffset).single()
        assertNotNull(target.createPointer().dereference())
        val referenced = ids.first { it.role == IdentifierRole.TYPE_REFERENCE }.reference!!.resolve() as WebIDLPsiIdentifier
        val referencedHtml = webIDLDeclarationDocumentation(referenced)
        assertTrue(referencedHtml, referencedHtml.contains("A node &lt;with&gt; children."))
        assertTrue(referencedHtml, referencedHtml.contains("node.webidl"))
    }

    fun testCommentsDoNotLeakFromPreviousDeclarationsOrBlankLines() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Example {
                attribute long first; // Comment on first.
                attribute long second;
                // Detached comment.

                attribute long third;
                // Line one.
                // Line two & more.
                attribute long fourth;
            };
        """.trimIndent())
        val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java).filter { it.role == IdentifierRole.ATTRIBUTE }
        assertFalse(webIDLDeclarationDocumentation(ids[1]).contains("Comment on first"))
        assertFalse(webIDLDeclarationDocumentation(ids[2]).contains("Detached comment"))
        assertTrue(webIDLDeclarationDocumentation(ids[3]).contains("Line one.<br>Line two &amp; more."))
    }
}
