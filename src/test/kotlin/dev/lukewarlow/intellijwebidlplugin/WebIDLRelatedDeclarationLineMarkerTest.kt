package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.codeInsight.navigation.NavigationGutterIconRenderer
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLRelatedDeclarationLineMarkerTest : BasePlatformTestCase() {
    private fun identifiers(file: PsiFile) = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
    private fun add(path: String, text: String) = myFixture.addFileToProject(path, text)
    private fun markers(provider: RelatedItemLineMarkerProvider, element: PsiElement): List<LineMarkerInfo<*>> {
        val markers = mutableListOf<LineMarkerInfo<*>>()
        provider.collectSlowLineMarkers(listOf(element), markers)
        return markers
    }

    private fun assertTargets(provider: RelatedItemLineMarkerProvider, declaration: WebIDLPsiIdentifier,
                              expected: List<WebIDLPsiIdentifier>, tooltip: String) {
        assertEmpty(markers(provider, declaration)) // Never attach an icon to a non-leaf.
        val marker = markers(provider, declaration.firstChild).single() as RelatedItemLineMarkerInfo<*>
        assertEquals(declaration.firstChild, marker.element)
        val renderer = marker.navigationHandler as NavigationGutterIconRenderer
        assertEquals(tooltip, marker.lineMarkerTooltip)
        assertSameElements(renderer.targetElements, expected)
        assertSameElements(marker.createGotoRelatedItems().map { it.element }, expected)
        assertTrue(renderer.isNavigateAction)
    }

    fun testPrimaryAndPartialMarkersForAllFourKinds() {
        val cases = listOf(
            Triple("interface", IdentifierRole.INTERFACE, IdentifierRole.PARTIAL_INTERFACE),
            Triple("dictionary", IdentifierRole.DICTIONARY, IdentifierRole.PARTIAL_DICTIONARY),
            Triple("interface mixin", IdentifierRole.MIXIN, IdentifierRole.PARTIAL_MIXIN),
            Triple("namespace", IdentifierRole.NAMESPACE, IdentifierRole.PARTIAL_NAMESPACE),
        )
        for ((keyword, primaryRole, partialRole) in cases) {
            // Same spelling for different kinds tests that relationships stay kind-specific.
            val primary = identifiers(add("${primaryRole}/primary.webidl", "$keyword Shared {};")).single()
            val first = identifiers(add("${primaryRole}/first.idl", "partial $keyword Shared {};")).single()
            val second = identifiers(add("${primaryRole}/second.webidl", "partial $keyword Shared {};")).single()
            assertEquals(primaryRole, primary.role)
            assertEquals(partialRole, first.role)
            assertTargets(WebIDLPartialDefinitionsLineMarkerProvider(), primary, listOf(first, second), "Go to partial definitions")
            assertTargets(WebIDLPrimaryDefinitionLineMarkerProvider(), first, listOf(primary), "Go to primary definition")
            assertTargets(WebIDLPrimaryDefinitionLineMarkerProvider(), second, listOf(primary), "Go to primary definition")
        }
    }

    fun testMixinRelationshipsHaveDeclarationTargetsAndNoDuplicates() {
        val element = identifiers(add("element.webidl", "interface Element {}; partial interface Element {};")).first()
        val document = identifiers(add("document.webidl", "interface Document {};")).single()
        val parent = identifiers(add("parent.webidl", "interface mixin ParentNode {}; partial interface mixin ParentNode {};")).first()
        val extra = identifiers(add("extra.webidl", "interface mixin Extra {};")).single()
        add("includes.idl", """
            Element includes ParentNode;
            Document includes ParentNode;
            Element includes Extra;
            Element includes ParentNode;
            Element includes Missing;
            MissingInterface includes ParentNode;
        """.trimIndent())
        add("unrelated.webidl", """
            dictionary ParentNode {};
            namespace Element {};
            interface Other { attribute ParentNode Element; };
            // Other includes ParentNode;
        """.trimIndent())
        assertTargets(WebIDLIncludedMixinsLineMarkerProvider(), element, listOf(parent, extra), "Go to included mixins")
        assertTargets(WebIDLIncludedMixinsLineMarkerProvider(), document, listOf(parent), "Go to included mixins")
        assertTargets(WebIDLMixinConsumersLineMarkerProvider(), parent, listOf(element, document), "Go to interfaces including this mixin")
        assertTargets(WebIDLMixinConsumersLineMarkerProvider(), extra, listOf(element), "Go to interfaces including this mixin")
    }

    fun testNoMarkersForUnrelatedDeclarationsOrMissingTargets() {
        val file = add("unrelated.webidl", """
            [Exposed=*] interface Alone { const long C = 1; undefined run(long arg); };
            partial interface Missing {};
            interface mixin Unused {};
            dictionary Options { long count; };
            callback Handler = undefined (long value);
        """.trimIndent())
        for (provider in providers()) {
            for (id in identifiers(file)) assertEmpty(markers(provider, id.firstChild))
        }
    }

    fun testRelationshipsFollowCommittedEdits() {
        val primary = identifiers(add("primary.webidl", "interface Example {};")).single()
        val partial = add("partial.webidl", "partial interface Example {};")
        val includes = add("includes.webidl", "Example includes Extra;")
        val mixin = identifiers(add("mixin.webidl", "interface mixin Extra {};")).single()
        assertTargets(WebIDLPartialDefinitionsLineMarkerProvider(), primary, identifiers(partial).toList(), "Go to partial definitions")
        assertTargets(WebIDLIncludedMixinsLineMarkerProvider(), primary, listOf(mixin), "Go to included mixins")
        for ((file, text) in listOf(partial to "partial interface Other {};", includes to "Other includes Extra;")) {
            val document = PsiDocumentManager.getInstance(project).getDocument(file)!!
            WriteCommandAction.runWriteCommandAction(project) { document.setText(text) }
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }
        assertEmpty(markers(WebIDLPartialDefinitionsLineMarkerProvider(), primary.firstChild))
        assertEmpty(markers(WebIDLIncludedMixinsLineMarkerProvider(), primary.firstChild))
        assertEmpty(markers(WebIDLMixinConsumersLineMarkerProvider(), mixin.firstChild))
    }

    fun testProvidersAreRegisteredAndIndividuallyNamed() {
        val registered = com.intellij.codeInsight.daemon.LineMarkerProviders.getInstance().allForLanguage(WebIDLLanguage)
        assertSize(4, providers().map { it.name }.toSet())
        for (provider in providers()) {
            assertNotNull(provider.name)
            assertNotNull(provider.icon)
            assertTrue(registered.any { it.javaClass == provider.javaClass })
        }
    }

    private fun providers() = listOf(WebIDLPartialDefinitionsLineMarkerProvider(), WebIDLPrimaryDefinitionLineMarkerProvider(),
        WebIDLIncludedMixinsLineMarkerProvider(), WebIDLMixinConsumersLineMarkerProvider())
}
