package dev.lukewarlow.intellijwebidlplugin

import com.intellij.openapi.paths.WebReference
import com.intellij.openapi.util.TextRange
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLExtendedAttributeTest : BasePlatformTestCase() {
    fun testHtmlAttributesAlongsideWebIdlAttributes() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Exposed=Window, Serializable, Transferable, SameAgentCluster] interface Example {
                [HTMLConstructor] constructor();
                [CEReactions, Reflect, ReflectRange=(1, 100), ReflectDefault=10] attribute unsigned long count;
                [ReflectSetter] attribute long tabIndex;
                [ReflectURL="src"] attribute USVString source;
                [ReflectNonNegative] attribute long size;
                [ReflectPositive] attribute double scale;
                [ReflectPositiveWithFallback] attribute unsigned long span;
                [Custom=CEReactions, reflect] attribute DOMString Reflect;
            };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val attributes = PsiTreeUtil.findChildrenOfType(file, WebIDLExtendedAttributeName::class.java)
        val expected = listOf(
            "https://webidl.spec.whatwg.org/#Exposed",
            "structured-data.html#serializable", "structured-data.html#transferable", "structured-data.html#sameagentcluster",
            "dom.html#htmlconstructor", "custom-elements.html#cereactions",
            "common-dom-interfaces.html#xattr-reflect", "common-dom-interfaces.html#xattr-reflectrange",
            "common-dom-interfaces.html#xattr-reflectdefault", "common-dom-interfaces.html#xattr-reflectsetter",
            "common-dom-interfaces.html#xattr-reflecturl", "common-dom-interfaces.html#xattr-reflectnonnegative",
            "common-dom-interfaces.html#xattr-reflectpositive", "common-dom-interfaces.html#xattr-reflectpositivewithfallback",
        ).map { if (it.startsWith("https:")) it else "https://html.spec.whatwg.org/multipage/$it" }
        assertEquals(expected, attributes.mapNotNull { (file.findReferenceAt(it.textOffset + 1) as? WebReference)?.url })
        for (attribute in attributes.take(expected.size)) {
            assertTrue((attribute.reference!!.resolve() as Navigatable).canNavigate())
            assertSize(1, WebIDLDocumentationTargetProvider().documentationTargets(file, attribute.textOffset))
        }
        assertNull(attributes.single { it.text == "Custom" }.reference)
        assertNull(attributes.single { it.text == "reflect" }.reference)
        assertNull(file.findReferenceAt(file.text.indexOf("Custom=CEReactions") + "Custom=".length + 1))
        assertNull(file.findReferenceAt(file.text.indexOf("DOMString Reflect") + "DOMString ".length + 1))
    }

    fun testSpecNavigationInEveryAttributePosition() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Exposed=(Window,Worker), SecureContext, LegacyWindowAlias=OldExample]
            interface Example {
                [SameObject] readonly attribute Example value;
                undefined run([Clamp] long count, optional sequence<[AllowShared] ArrayBuffer> buffers);
            };
            typedef [LegacyNullToEmptyString] DOMString Text;
            dictionary Options { [EnforceRange] long count; };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val attributes = PsiTreeUtil.findChildrenOfType(file, WebIDLExtendedAttributeName::class.java)
        assertEquals(listOf("Exposed", "SecureContext", "LegacyWindowAlias", "SameObject", "Clamp", "AllowShared",
            "LegacyNullToEmptyString", "EnforceRange"), attributes.map { it.text })
        for (attribute in attributes) {
            // Exercise the same reference lookup used by Go to Declaration / Cmd-click.
            val reference = file.findReferenceAt(attribute.textOffset + 1) as WebReference
            assertEquals("https://webidl.spec.whatwg.org/#${attribute.text}", reference.url)
            assertEquals(TextRange(0, attribute.textLength), reference.rangeInElement)
            assertTrue((reference.resolve() as Navigatable).canNavigate())
            assertSize(1, WebIDLDocumentationTargetProvider().documentationTargets(file, attribute.textOffset))
        }
    }

    fun testPayloadsUnknownAttributesAndOrdinaryNamesAreNotSpecLinks() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            // [SecureContext]
            [Custom=(Exposed, [Clamp], {SameObject}), PutForwards=Replaceable,
             LegacyFactoryFunction=Factory(DOMString SecureContext, long Exposed),
             Values=("SecureContext", "Clamp"), exposed,]
            interface SecureContext {
                attribute long SameObject;
                undefined run(optional sequence<long> values = []);
            };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val attributes = PsiTreeUtil.findChildrenOfType(file, WebIDLExtendedAttributeName::class.java)
        assertEquals(listOf("Custom", "PutForwards", "LegacyFactoryFunction", "Values", "exposed"), attributes.map { it.text })
        assertEquals(listOf("PutForwards", "LegacyFactoryFunction"), attributes.filter { it.reference != null }.map { it.text })
        for (name in listOf("Exposed", "Clamp", "SameObject", "Replaceable", "SecureContext")) {
            for (match in Regex(name).findAll(file.text)) {
                assertFalse(file.findReferenceAt(match.range.first + 1) is WebReference)
            }
        }
    }

    fun testIncompleteAttributeListsKeepNavigationAndRecover() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE,
            "[Exposed=Window, SecureContext\ninterface Example {};\n[SameObject] interface Other {};")
        assertNotEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val attributes = PsiTreeUtil.findChildrenOfType(file, WebIDLExtendedAttributeName::class.java)
        assertEquals(listOf("Exposed", "SecureContext", "SameObject"), attributes.map { it.text })
        assertTrue(attributes.all { it.reference is WebReference })
        assertEquals(listOf("Example", "Other"),
            PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java).map { it.text })
    }
}
