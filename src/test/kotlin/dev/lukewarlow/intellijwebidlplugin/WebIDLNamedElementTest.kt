package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.TargetElementUtil
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLNamedElementTest : BasePlatformTestCase() {
    private fun identifiers(file: PsiFile) = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)

    fun testNamedMembersInAllDeclarationContexts() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Example {
                const unsigned short READY = 1;
                readonly attribute DOMString label;
                constructor(optional DOMString name = "");
                undefined run(DOMString value);
                undefined run(long value);
                static Example create(optional long count = 0);
                getter DOMString item(unsigned long index);
                getter DOMString (unsigned long index);
                setter undefined (unsigned long index, DOMString value);
                deleter boolean (DOMString name);
                stringifier;
                iterable<DOMString>;
                async_iterable<DOMString>(optional long limit = 0);
            };
            partial interface Example { undefined extra(DOMString... values); };
            interface mixin Extra { const long FLAG = 2; undefined mix(boolean enabled); };
            partial interface mixin Extra { undefined more(); };
            namespace Tools { const long LIMIT = 3; undefined log(DOMString message); };
            partial namespace Tools { undefined debug(); };
            callback Handler = undefined (Example target, optional long count = 0);
            callback interface Listener { undefined handle(Example target); };
            dictionary Options { required DOMString id; long count = 1; };
            partial dictionary Options { boolean enabled = false; };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val ids = identifiers(file)
        assertEquals(listOf("run", "run", "create", "item", "extra", "mix", "more", "log", "debug", "handle"),
            ids.filter { it.role == IdentifierRole.OPERATION }.map { it.name })
        assertEquals(listOf("READY", "FLAG", "LIMIT"), ids.filter { it.role == IdentifierRole.CONSTANT }.map { it.name })
        assertEquals(listOf("id", "count", "enabled"), ids.filter { it.role == IdentifierRole.DICTIONARY_MEMBER }.map { it.name })
        assertEquals(listOf("name", "value", "value", "count", "index", "index", "index", "value", "name", "limit",
            "values", "enabled", "message", "target", "count", "target"),
            ids.filter { it.role == IdentifierRole.ARGUMENT }.map { it.name })
        for (id in ids.filter { it.role in WebIDLPsiIdentifier.MEMBER_DECLARATIONS }) {
            assertNull(id.reference)
            assertEquals(id, id.nameIdentifier)
            myFixture.editor.caretModel.moveToOffset(id.textOffset)
            assertNull(TargetElementUtil.findTargetElement(myFixture.editor, TargetElementUtil.ELEMENT_NAME_ACCEPTED))
        }
    }

    fun testMemberAndArgumentNamesCannotBecomeTypeTargets() {
        myFixture.addFileToProject("members.webidl", """
            interface Container {
                const long Missing = 1;
                undefined Missing(long Missing);
                attribute long Missing;
            };
            dictionary Options { long Missing; };
        """.trimIndent())
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, "interface Uses { attribute Missing value; };")
        val reference = identifiers(file).single { it.role == IdentifierRole.TYPE_REFERENCE }.reference!!
        assertNull(reference.resolve())
        val type = myFixture.addFileToProject("type.webidl", "interface Missing {};")
        assertEquals(identifiers(type).single(), reference.resolve())
    }

    fun testRenamingMembersAndArgumentsIsLocalAndAllowsKeywordNames() {
        for ((role, original, replacement) in listOf(
            Triple(IdentifierRole.OPERATION, "run", "getter"),
            Triple(IdentifierRole.ARGUMENT, "input", "attribute"),
            Triple(IdentifierRole.CONSTANT, "FLAG", "const"),
            Triple(IdentifierRole.DICTIONARY_MEMBER, "option", "required"),
        )) {
            val source = """
                interface Example { const long FLAG = 1; undefined run(long input); };
                dictionary Options { long option; };
                interface Other { const long FLAG = 1; undefined run(long input); };
                dictionary OtherOptions { long option; };
            """.trimIndent()
            val file = myFixture.configureByText(WebIDLFileType.INSTANCE, source)
            val declaration = identifiers(file).first { it.role == role }
            myFixture.renameElement(declaration, replacement)
            assertEquals(source.replaceFirst(original, replacement), file.text)
            assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
            assertEquals(replacement, identifiers(file).first { it.role == role }.name)
        }
    }
}
