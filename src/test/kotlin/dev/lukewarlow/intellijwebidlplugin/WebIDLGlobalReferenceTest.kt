package dev.lukewarlow.intellijwebidlplugin

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiPolyVariantReference
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLGlobalReferenceTest : BasePlatformTestCase() {
    private fun globalReferences(file: PsiFile) = PsiTreeUtil.findChildrenOfType(file, WebIDLGlobalName::class.java)
        .filter { it.node.elementType == WebIDLStructure.GLOBAL_NAME }
        .map { file.findReferenceAt(it.textOffset) as PsiPolyVariantReference }
    private fun references(file: PsiFile) = PsiTreeUtil.findChildrenOfType(file, WebIDLGlobalName::class.java)
        .filter { it.node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME }
        .map { file.findReferenceAt(it.textOffset) as PsiPolyVariantReference }

    private fun targets(reference: PsiPolyVariantReference) = reference.multiResolve(false)
        .map { (it.element as WebIDLPsiIdentifier).text }.toSet()

    fun testSingleListSharedAndWildcardExposuresAcrossFiles() {
        myFixture.addFileToProject("foo.webidl", "[Global=Foobar] interface FooGlobal {};")
        myFixture.addFileToProject("buz.idl", "[Global=(Foobar, Buz)] interface BuzGlobal {};")
        myFixture.addFileToProject("other.webidl", "[Global=Other] interface OtherGlobal {};")
        myFixture.addFileToProject("unrelated.webidl", """
            interface Foobar {};
            [Custom=Foobar] interface Unrelated {};
            interface Members { [Global=Foobar] attribute long invalid; };
            [Global=Foobar] namespace InvalidNamespace {};
            // [Global=Foobar] interface Comment {};
            [Global=Foobar] partial interface FooGlobal {};
        """.trimIndent())
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Exposed=Foobar] interface Single {};
            [Exposed=(Foobar, Buz, Missing)] interface List {};
            [Exposed=*] interface All {};
            [Exposed=Foobar] namespace Tools {};
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val refs = references(file)
        assertEquals(listOf(setOf("FooGlobal", "BuzGlobal"), setOf("FooGlobal", "BuzGlobal"),
            setOf("BuzGlobal"), emptySet(), setOf("FooGlobal", "BuzGlobal", "OtherGlobal"),
            setOf("FooGlobal", "BuzGlobal")), refs.map(::targets))
        assertNull(refs[0].resolve()) // Multiple global interfaces require the navigation chooser.
        assertEquals("BuzGlobal", refs[2].resolve()!!.text)
        assertNull(refs[3].resolve())
    }

    fun testCommittedEditsUpdateAliasesAndWildcardTargets() {
        val global = myFixture.addFileToProject("global.webidl", "[Global=Foobar] interface Original {};")
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE,
            "[Exposed=Foobar] interface Single {}; [Exposed=*] interface All {};")
        val refs = references(file)
        assertEquals(listOf(setOf("Original"), setOf("Original")), refs.map(::targets))
        val document = PsiDocumentManager.getInstance(project).getDocument(global)!!
        WriteCommandAction.runWriteCommandAction(project) { document.setText("[Global=Buz] interface Changed {};") }
        PsiDocumentManager.getInstance(project).commitDocument(document)
        assertEquals(listOf(emptySet(), setOf("Changed")), refs.map(::targets))
        WriteCommandAction.runWriteCommandAction(project) { document.setText("interface Changed {};") }
        PsiDocumentManager.getInstance(project).commitDocument(document)
        assertTrue(refs.all { targets(it).isEmpty() })
    }

    fun testRenamingAnInterfacePreservesItsGlobalAliases() {
        val global = myFixture.addFileToProject("global.webidl", "[Global=Foobar] interface Original {};")
        val uses = myFixture.addFileToProject("uses.webidl", "[Exposed=(Foobar)] interface Uses {}; [Exposed=*] interface All {};")
        myFixture.configureFromExistingVirtualFile(global.virtualFile)
        myFixture.renameElement(PsiTreeUtil.findChildOfType(global, WebIDLPsiIdentifier::class.java)!!, "Renamed")
        assertEquals("[Global=Foobar] interface Renamed {};", global.text)
        assertEquals("[Exposed=(Foobar)] interface Uses {}; [Exposed=*] interface All {};", uses.text)
        assertEquals(listOf(setOf("Renamed"), setOf("Renamed")), references(uses).map(::targets))
    }

    fun testBlinkConditionalExposureReferencesOnlyGlobals() {
        myFixture.addFileToProject("window.webidl", "[Global=Window] interface BrowserWindow {};")
        myFixture.addFileToProject("worker.webidl", "[Global=Worker] interface WorkerScope {};")
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE,
            "[Exposed(Window Feature1, Worker Feature2)] interface Example {};")
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        assertEquals(listOf(setOf("BrowserWindow"), setOf("WorkerScope")), references(file).map(::targets))
        assertNull(file.findReferenceAt(file.text.indexOf("Feature1") + 1))
        assertNull(file.findReferenceAt(file.text.indexOf("Feature2") + 1))
    }

    fun testGlobalAliasNavigationFiltersEachAliasAndIncludesWildcardConditionalAndMembers() {
        myFixture.addFileToProject("apis.webidl", """
            [Exposed=Worker] interface Common {};
            [Exposed=DedicatedWorker] interface Dedicated {};
            [Exposed=*] interface Everywhere {};
            [Exposed(Worker Feature)] interface Conditional {};
            [Exposed=(Worker,DedicatedWorker)] interface Both {};
            [Exposed=Window] interface Unrelated {};
            [Exposed=DedicatedWorker] partial interface Dedicated {};
            [Exposed=Worker] namespace Tools {};
            interface Members { [Exposed=Worker] undefined run(); };
            [Custom=(Worker,DedicatedWorker)] interface Custom {};
        """.trimIndent())
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE,
            "[Global=(Worker,DedicatedWorker),Exposed=DedicatedWorker] interface Scope {};")
        val refs = globalReferences(file)
        assertEquals(setOf("Common", "Everywhere", "Conditional", "Both", "Tools", "run"), targets(refs[0]))
        assertEquals(setOf("Dedicated", "Everywhere", "Both"), targets(refs[1]))
        assertSize(4, refs[1].multiResolve(false).toList()) // Primary and partial remain separate destinations.
        assertTrue(refs.all { it.resolve() == null }) // IntelliJ offers the multiple-target chooser.
        assertTrue(refs.all { "Scope" !in targets(it) })
        assertEmpty(refs[0].variants)
    }

    fun testGlobalAliasSameFileTargetsAndUnusedAlias() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Global=Window,Exposed=Window] interface Scope {};
            [Global=Unused] interface UnusedScope {};
            [Exposed=Window] interface API {};
        """.trimIndent())
        val refs = globalReferences(file)
        assertEquals("API", refs[0].resolve()!!.text)
        myFixture.editor.caretModel.moveToOffset(refs[0].element.textOffset + 1)
        assertNotNull(com.intellij.codeInsight.navigation.CtrlMouseHandler.getGoToDeclarationOrUsagesText(myFixture.editor))
        assertEquals(refs[0].resolve(), com.intellij.codeInsight.TargetElementUtil.findTargetElement(myFixture.editor,
            com.intellij.codeInsight.TargetElementUtil.REFERENCED_ELEMENT_ACCEPTED))
        assertNull(refs[1].resolve())
        assertTrue(refs[1].isSoft) // Unused global aliases are not unresolved-reference errors.
        val scope = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java).first()
        assertEquals(setOf("Scope"), targets(references(file).first())) // Forward Exposed navigation is unchanged.
        assertEquals("Scope", scope.name)
        com.intellij.testFramework.DumbModeTestUtils.runInDumbModeSynchronously(project) {
            assertEquals(setOf("API"), targets(refs[0]))
        }
    }

    fun testGlobalAliasTargetsRefreshAfterCrossFileEditsAndRenamePreservesAlias() {
        val api = myFixture.addFileToProject("api.webidl", "[Exposed=Window] interface API {};")
        val globals = myFixture.configureByText(WebIDLFileType.INSTANCE, "[Global=Window] interface Scope {};")
        val ref = globalReferences(globals).single()
        assertEquals(setOf("API"), targets(ref))
        val document = PsiDocumentManager.getInstance(project).getDocument(api)!!
        WriteCommandAction.runWriteCommandAction(project) { document.setText("[Exposed=Worker] interface Changed {};") }
        PsiDocumentManager.getInstance(project).commitDocument(document)
        assertEmpty(ref.multiResolve(false).toList())
        WriteCommandAction.runWriteCommandAction(project) { document.setText("[Exposed=*] interface Changed {};") }
        PsiDocumentManager.getInstance(project).commitDocument(document)
        assertEquals(setOf("Changed"), targets(ref))
        myFixture.renameElement(ref.resolve()!!, "RenamedAPI")
        assertEquals("[Global=Window] interface Scope {};", globals.text)
        assertEquals(setOf("RenamedAPI"), targets(ref))
    }

    fun testInvalidGlobalContextsHaveNoReverseNavigation() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Global=Window] namespace Tools {};
            [Global=Window] partial interface Scope {};
            interface Members { [Global=Window] attribute long value; };
            [Exposed=Window] interface API {};
        """.trimIndent())
        val names = PsiTreeUtil.findChildrenOfType(file, WebIDLGlobalName::class.java)
            .filter { it.node.elementType == WebIDLStructure.GLOBAL_NAME }
        assertSize(3, names)
        assertTrue(names.all { it.reference == null })
    }

}
