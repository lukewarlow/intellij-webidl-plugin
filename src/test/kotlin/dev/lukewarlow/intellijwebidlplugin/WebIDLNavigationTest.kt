package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.TargetElementUtil
import com.intellij.codeInsight.navigation.CtrlMouseHandler
import com.intellij.ide.structureView.StructureViewTreeElement
import com.intellij.navigation.NavigationItem
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.Processor
import com.intellij.util.indexing.FindSymbolParameters

class WebIDLNavigationTest : BasePlatformTestCase() {
    private fun names(contributor: WebIDLChooseByNameContributor, scope: GlobalSearchScope = GlobalSearchScope.projectScope(project)): Set<String> {
        val names = mutableSetOf<String>()
        contributor.processNames(Processor { names.add(it); true }, scope, null)
        return names
    }

    private fun items(contributor: WebIDLChooseByNameContributor, name: String,
                      scope: GlobalSearchScope = GlobalSearchScope.projectScope(project)): List<NavigationItem> {
        val result = mutableListOf<NavigationItem>()
        contributor.processElementsWithName(name, Processor { result.add(it); true }, FindSymbolParameters(name, name, scope))
        return result
    }

    fun testStructureViewShowsDefinitionsMembersOverloadsAndArguments() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Exposed=Window] interface Example {
                constructor(DOMString label);
                const long READY = 1;
                readonly attribute DOMString name;
                undefined run(DOMString value);
                undefined run(long value);
                getter DOMString (unsigned long index);
                iterable<DOMString>;
            };
            partial interface Example { undefined extra(); };
            interface mixin Extra { attribute boolean enabled; };
            namespace Tools { undefined log(DOMString message); };
            dictionary Options { required DOMString id; };
            callback Handler = undefined (Example target);
            typedef sequence<Example> Examples;
            enum Choice { "one", "two" };
            Example includes Extra;
        """.trimIndent())
        val model = WebIDLStructureViewFactory().getStructureViewBuilder(file).createStructureViewModel(myFixture.editor)
        try {
            val root = model.root
            assertSize(8, root.children)
            val example = root.children[0] as StructureViewTreeElement
            assertEquals("interface Example", example.presentation.presentableText)
            val members = example.children.map { it as StructureViewTreeElement }
            assertEquals(listOf("constructor(DOMString label)", "const long READY = 1", "readonly attribute DOMString name",
                "undefined run(DOMString value)", "undefined run(long value)", "getter DOMString (unsigned long index)",
                "iterable<DOMString>"), members.map { it.presentation.presentableText })
            assertTrue(members.all { it.canNavigateToSource() })
            assertEquals("value", members[3].children.single().presentation.presentableText)
            assertEmpty(members[3].children.single().children)
            assertTrue(root.children[1].presentation.presentableText!!.startsWith("partial interface Example"))
            val field = members[2].value as WebIDLPsiIdentifier
            myFixture.editor.caretModel.moveToOffset(field.textOffset)
            assertEquals(field, model.currentEditorElement)
            myFixture.editor.caretModel.moveToOffset(file.text.indexOf("readonly attribute DOMString") + "readonly attribute ".length)
            assertEquals(field, model.currentEditorElement)
        } finally { Disposer.dispose(model) }
    }

    fun testClassAndSymbolSearchHaveCorrectDeclarationKinds() {
        myFixture.addFileToProject("types.webidl", """
            interface Element { const long READY = 1; attribute DOMString title; undefined run(long argumentOnly); };
            dictionary Options { long count; };
            interface mixin Extra {};
            namespace Tools {};
            enum Choice { "StringOnly" };
            callback Handler = undefined (long callbackArgument);
            callback interface Listener { undefined handle(); };
            typedef long NumberAlias;
            partial interface PartialOnly {};
            // interface CommentOnly {};
        """.trimIndent())
        myFixture.addFileToProject("uses.webidl", "partial interface Element { undefined run(DOMString value); }; interface Uses { attribute Unresolved value; };")
        val classes = WebIDLGoToClassContributor()
        assertSameElements(names(classes), "Element", "Options", "Extra", "Choice", "Handler", "Listener", "NumberAlias", "Uses")
        assertSize(1, items(classes, "Element"))
        val symbols = WebIDLGoToSymbolContributor()
        assertContainsElements(names(symbols), "Element", "Tools", "PartialOnly", "READY", "title", "run", "count", "handle", "value")
        assertDoesntContain(names(symbols), "argumentOnly", "callbackArgument", "CommentOnly", "StringOnly", "Unresolved")
        val overloads = items(symbols, "run")
        assertSize(2, overloads)
        assertSameElements(overloads.map { it.presentation!!.presentableText }, "undefined run(long argumentOnly)", "undefined run(DOMString value)")
        assertTrue(overloads.all { it.canNavigateToSource() })
        assertTrue(overloads.all { it.presentation!!.locationString!!.contains("Element") })
        assertSize(2, items(symbols, "Element")) // Primary and partial definitions remain distinct results.
    }

    fun testSearchHonoursScopeAndStopsProcessors() {
        val a = myFixture.addFileToProject("a.webidl", "interface Alpha { undefined shared(); };")
        myFixture.addFileToProject("b.webidl", "interface Beta { undefined shared(); };")
        val scope = GlobalSearchScope.fileScope(a)
        val symbols = WebIDLGoToSymbolContributor()
        assertSameElements(names(symbols, scope), "Alpha", "shared")
        assertSize(1, items(symbols, "shared", scope))
        var processed = 0
        symbols.processNames(Processor { processed++; false }, GlobalSearchScope.projectScope(project), null)
        assertEquals(1, processed)
        processed = 0
        symbols.processElementsWithName("shared", Processor { processed++; false }, FindSymbolParameters.simple(project, false))
        assertEquals(1, processed)
    }

    fun testSymbolSearchTracksCommittedRenames() {
        val file = myFixture.addFileToProject("change.webidl", "interface Before { undefined oldName(); };")
        val symbols = WebIDLGoToSymbolContributor()
        assertContainsElements(names(symbols), "Before", "oldName")
        val document = PsiDocumentManager.getInstance(project).getDocument(file)!!
        WriteCommandAction.runWriteCommandAction(project) { document.setText("interface After { undefined newName(); };") }
        PsiDocumentManager.getInstance(project).commitDocument(document)
        assertContainsElements(names(symbols), "After", "newName")
        assertDoesntContain(names(symbols), "Before", "oldName")
        assertEmpty(items(symbols, "oldName"))
    }

    fun testMemberNamesDoNotOfferCtrlClickButReferencesStillDo() {
        myFixture.addFileToProject("type.webidl", "interface Value {};")
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Example {
                const long FLAG = 1;
                attribute Value Value;
                undefined Value(long Value);
            };
            dictionary Options { long Value; };
        """.trimIndent())
        val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
        for (member in ids.filter { it.role in WebIDLPsiIdentifier.MEMBER_DECLARATIONS }) {
            myFixture.editor.caretModel.moveToOffset(member.textOffset + 1)
            assertNull(member.reference)
            assertNull(TargetElementUtil.getNamedElement(member.firstChild))
            assertNull(CtrlMouseHandler.getGoToDeclarationOrUsagesText(myFixture.editor))
        }
        val reference = ids.single { it.role == IdentifierRole.TYPE_REFERENCE }
        myFixture.editor.caretModel.moveToOffset(reference.textOffset + 1)
        assertNotNull(CtrlMouseHandler.getGoToDeclarationOrUsagesText(myFixture.editor))
        assertEquals(reference.reference!!.resolve(), TargetElementUtil.findTargetElement(myFixture.editor, TargetElementUtil.REFERENCED_ELEMENT_ACCEPTED))
    }

    fun testNextPreviousMemberOffsetsExcludeArgumentsAndReferences() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Example {
                constructor(long arg);
                attribute long value;
                undefined run(long arg);
                iterable<DOMString>;
            };
            dictionary Options {
                long count;
            };
        """.trimIndent())
        val offsets = WebIDLMemberNavigationOffsetProvider().getMethodNavigationOffsets(file, 0)!!
        assertEquals(listOf("Example", "constructor", "value", "run", "iterable", "Options", "count"),
            offsets.map { file.findElementAt(it)!!.text })
        assertTrue(offsets.toList().zipWithNext().all { it.first < it.second })
        myFixture.editor.caretModel.moveToOffset(offsets[0])
        myFixture.performEditorAction("MethodDown")
        assertEquals(offsets[1], myFixture.editor.caretModel.offset)
        myFixture.performEditorAction("MethodUp")
        assertEquals(offsets[0], myFixture.editor.caretModel.offset)
    }
}
