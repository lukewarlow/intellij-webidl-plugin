package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLExposureNavigationTest : BasePlatformTestCase() {
    private fun ids(file: PsiFile) = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
    private fun markers(provider: RelatedItemLineMarkerProvider, element: PsiElement): List<RelatedItemLineMarkerInfo<*>> {
        val markers = mutableListOf<LineMarkerInfo<*>>()
        provider.collectSlowLineMarkers(listOf(element), markers)
        return markers.map { it as RelatedItemLineMarkerInfo<*> }
    }
    private fun markerTargets(provider: RelatedItemLineMarkerProvider, element: PsiElement): List<PsiElement> =
        markers(provider, element).flatMap { it.createGotoRelatedItems().mapNotNull { item -> item.element } }

    fun testSelfExposureHasNoNavigationMarkerButKeepsGlobalReferences() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Global=(Worker, DedicatedWorker), Exposed=DedicatedWorker]
            interface SampleDedicatedWorker {};
        """.trimIndent())
        val declaration = ids(file).single()
        assertEmpty(markers(WebIDLExposureGlobalsLineMarkerProvider(), declaration.firstChild))
        assertEmpty(markers(WebIDLExposedDeclarationsLineMarkerProvider(), declaration.firstChild))
        val exposed = PsiTreeUtil.findChildrenOfType(file, WebIDLGlobalName::class.java)
            .single { it.node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME }
        assertEquals(declaration, exposed.reference!!.resolve())
    }

    fun testExposureTooltipsIdentifyActionAndTargetsOnRenderedGutters() {
        val globals = myFixture.addFileToProject("globals.webidl", """
            [Global=Worker] interface FirstScope {};
            [Global=Worker] interface SecondScope {};
        """.trimIndent())
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, "[Exposed=Worker] interface API {};")
        val declaration = ids(file).single()
        val forward = markers(WebIDLExposureGlobalsLineMarkerProvider(), declaration.firstChild).single()
        val tooltip = "Go to globals exposing 'API': FirstScope, SecondScope"
        assertEquals(tooltip, forward.lineMarkerTooltip)
        assertEquals(tooltip, forward.createGutterRenderer()!!.tooltipText)
        val reverseMarker = markers(WebIDLExposedDeclarationsLineMarkerProvider(), ids(globals).first().firstChild).single()
        assertEquals("Go to declarations exposed on 'FirstScope': API", reverseMarker.createGutterRenderer()!!.tooltipText)
        assertTrue(myFixture.findAllGutters().any { it.tooltipText == tooltip })
    }

    fun testSharedGlobalMarkersExcludeSelfAndRetainOtherTargets() {
        val file = myFixture.addFileToProject("shared.webidl", """
            [Global=Worker, Exposed=Worker] interface FirstScope {};
            [Global=Worker, Exposed=Worker] interface SecondScope {};
            [Exposed=Worker] interface API {};
        """.trimIndent())
        val declarations = ids(file).toList()
        assertSameElements(markerTargets(WebIDLExposureGlobalsLineMarkerProvider(), declarations[0].firstChild), listOf(declarations[1]))
        assertSameElements(markerTargets(WebIDLExposedDeclarationsLineMarkerProvider(), declarations[0].firstChild), declarations.drop(1))
    }

    fun testExposureMarkersInBothDirectionsWithAliasesWildcardsAndBlinkConditions() {
        val globals = myFixture.addFileToProject("globals.webidl", """
            [Global=Window] interface BrowserWindow {};
            [Global=(Worker,DedicatedWorker)] interface DedicatedScope {};
            [Global=(Worker,SharedWorker)] interface SharedScope {};
        """.trimIndent())
        val apis = myFixture.addFileToProject("apis.webidl", """
            [Exposed=(Window,Worker)] interface Both {};
            [Exposed=*] interface Everywhere {};
            [Exposed(Worker Feature)] interface Conditional {};
            [Exposed=Window] partial interface Both {};
            [Exposed=Missing] interface Unknown {};
            [Custom=Window] interface Unrelated {};
        """.trimIndent())
        val scopes = ids(globals).toList()
        val definitions = ids(apis).filter { it.role in WEBIDL_SYMBOL_ROLES }
        val forward = WebIDLExposureGlobalsLineMarkerProvider()
        val reverse = WebIDLExposedDeclarationsLineMarkerProvider()
        assertSameElements(markerTargets(forward, definitions[0].firstChild), scopes)
        assertSameElements(markerTargets(forward, definitions[1].firstChild), scopes)
        assertSameElements(markerTargets(forward, definitions[2].firstChild), scopes.drop(1))
        assertSameElements(markerTargets(forward, definitions[3].firstChild), listOf(scopes[0]))
        assertEmpty(markerTargets(forward, definitions[4].firstChild))
        assertEmpty(markerTargets(forward, definitions[5].firstChild))
        assertEmpty(markerTargets(forward, definitions[0]))
        assertSameElements(markerTargets(reverse, scopes[0].firstChild), listOf(definitions[0], definitions[1], definitions[3]))
        for (scope in scopes.drop(1)) assertSameElements(markerTargets(reverse, scope.firstChild), definitions.take(3))
        assertTrue(webIDLDeclarationDocumentation(definitions[0]).contains("Exposed: Window, Worker"))
        assertTrue(webIDLDeclarationDocumentation(scopes[1]).contains("Global names: Worker, DedicatedWorker"))
    }

    fun testMemberSummariesUseContainerExposureWithoutRepeatingGutterIcons() {
        val file = myFixture.addFileToProject("local.webidl", """
            [Global=Window] interface Scope {};
            [Exposed=Window] interface API {
                attribute long inheritedExposure;
                [Exposed=*] undefined explicitExposure();
            };
        """.trimIndent())
        val declarations = ids(file).filter { it.role in WEBIDL_SYMBOL_ROLES }
        val inherited = declarations.single { it.text == "inheritedExposure" }
        val explicit = declarations.single { it.text == "explicitExposure" }
        assertTrue(webIDLDeclarationDocumentation(inherited).contains("Exposed: Window"))
        assertEmpty(markerTargets(WebIDLExposureGlobalsLineMarkerProvider(), inherited.firstChild))
        assertSameElements(markerTargets(WebIDLExposureGlobalsLineMarkerProvider(), explicit.firstChild), listOf(declarations[0]))
        assertSameElements(markerTargets(WebIDLExposedDeclarationsLineMarkerProvider(), declarations[0].firstChild), listOf(declarations[1], explicit))
    }

    fun testExposureIndexKeysExcludeFeatureFlagsAndUnknownPayloads() {
        val keys = WebIDLDeclarationIndex.indexText("""
            [Exposed(Window Feature,Worker AnotherFeature)] interface Conditional {};
            [Exposed=*] interface All {};
            interface Members { [Exposed=Window] undefined run(); };
            [Unknown=(Window,Worker)] interface Other {};
        """.trimIndent()).keys.filter { it.startsWith("@exposed:") }.toSet()
        assertEquals(setOf("@exposed:Window", "@exposed:Worker", "@exposed:*"), keys)
    }

    fun testPartialMembersInheritPrimaryExposureInDocumentation() {
        myFixture.addFileToProject("primary.webidl", "[Exposed=(Window,Worker)] interface API {};")
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, "partial interface API { attribute long value; };")
        for (declaration in ids(file)) {
            assertTrue(webIDLDeclarationDocumentation(declaration).contains("Exposed: Window, Worker"))
            assertSize(1, WebIDLDocumentationTargetProvider().documentationTargets(file, declaration.textOffset))
        }
        assertTrue(webIDLDeclarationDocumentation(ids(file).first()).contains("partial interface API"))
    }

    fun testExposureChangesFollowCrossFileEditsAndProvidersAreRegistered() {
        val global = ids(myFixture.addFileToProject("global.webidl", "[Global=Window] interface Scope {};")).single()
        val api = myFixture.addFileToProject("api.webidl", "[Exposed=Window] interface API {};")
        assertSameElements(webIDLExposedDeclarations(global).map { it.text }, "API")
        val doc = PsiDocumentManager.getInstance(project).getDocument(api)!!
        WriteCommandAction.runWriteCommandAction(project) { doc.setText("[Exposed=Worker] interface API {};") }
        PsiDocumentManager.getInstance(project).commitDocument(doc)
        assertEmpty(webIDLExposedDeclarations(global))
        val providers = com.intellij.codeInsight.daemon.LineMarkerProviders.getInstance().allForLanguage(WebIDLLanguage)
        assertTrue(providers.any { it is WebIDLExposureGlobalsLineMarkerProvider })
        assertTrue(providers.any { it is WebIDLExposedDeclarationsLineMarkerProvider })
        com.intellij.testFramework.DumbModeTestUtils.runInDumbModeSynchronously(project) {
            assertEmpty(markerTargets(WebIDLExposedDeclarationsLineMarkerProvider(), global.firstChild))
        }
    }
}
