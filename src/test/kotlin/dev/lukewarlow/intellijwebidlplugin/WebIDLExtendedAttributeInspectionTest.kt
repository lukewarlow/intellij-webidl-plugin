package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLExtendedAttributeInspectionTest : BasePlatformTestCase() {
    override fun setUp() {
        super.setUp()
        myFixture.enableInspections(WebIDLExtendedAttributeInspection())
    }

    private fun errors(attribute: String): List<String> {
        myFixture.configureByText(WebIDLFileType.INSTANCE, "[$attribute] interface Example {};")
        return myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description.orEmpty() }
    }

    private fun valid(attribute: String) = assertEmpty(attribute, errors(attribute))
    private fun invalid(attribute: String) {
        val errors = errors(attribute)
        assertTrue("$attribute: $errors", errors.any { it.startsWith("Invalid form for [${attribute.substringBefore('=').substringBefore('(')}]") })
    }

    fun testExposedStandardFormsAndMalformedValues() {
        for (attribute in listOf("Exposed=Window", "Exposed=(Window)", "Exposed=(Window, Worker)", "Exposed=*",
            "Exposed /* comment */ = (Window, /* comment */ Worker)", "Exposed=NotInThisCheckout")) valid(attribute)
        for (attribute in listOf("Exposed", "Exposed=", "Exposed=1", "Exposed=()", "Exposed=(Window,)",
            "Exposed=(Window,,Worker)", "Exposed=(Window, *)", "Exposed=(Window Worker)", "Exposed=Window Extra")) invalid(attribute)
    }

    fun testAllNoArgsAttributesAndWebKitReactions() {
        for ((name, definition) in WebIDLExtendedAttributes.definitions) {
            if (definition.standardForms != setOf(WebIDLAttributeForm.NO_ARGS)) continue
            valid(name)
            invalid("$name=123")
        }
        valid("CEReactions=Needed")
        valid("CEReactions=NotNeeded")
        valid("CEReactions=AnotherIdentifier") // Validate the Ident form, not WebKit's semantic value set.
        invalid("CEReactions=\"Needed\"")
        invalid("CEReactions()")
        invalid("CEReactions=(Needed, NotNeeded)")
    }

    fun testIdentifierAndNamedArgumentForms() {
        for (name in listOf("Global", "PutForwards", "LegacyNamespace", "LegacyWindowAlias")) {
            valid("$name=Name")
            invalid(name)
            invalid("$name=*")
            invalid("$name=123")
        }
        valid("Global=(Window, Worker)")
        valid("LegacyWindowAlias=(Alias1, Alias2)")
        invalid("PutForwards=(name, other)")
        invalid("LegacyNamespace=(name, other)")
        valid("LegacyFactoryFunction=Factory()")
        valid("LegacyFactoryFunction=Factory(DOMString name, optional sequence<DOMString> values = [])")
        invalid("LegacyFactoryFunction")
        valid("LegacyFactoryFunction=Factory") // Gecko's identifier-only compatibility form.
        invalid("LegacyFactoryFunction(DOMString name)")
        invalid("LegacyFactoryFunction=Factory() Extra()")
    }

    fun testHtmlReflectionForms() {
        for (name in listOf("Reflect", "ReflectSetter", "ReflectURL", "ReflectNonNegative", "ReflectPositive", "ReflectPositiveWithFallback")) {
            valid(name)
            valid("$name=\"content-name\"")
            invalid("$name=10")
            invalid("$name=(\"one\", \"two\")")
        }
        for (value in listOf("1", "-2", "0x10", "1.5", "-0.25", "1e3")) valid("ReflectDefault=$value")
        invalid("ReflectDefault")
        invalid("ReflectDefault=\"1\"")
        valid("ReflectRange=(0, 8)")
        invalid("ReflectRange")
        invalid("ReflectRange=(0)")
        invalid("ReflectRange=(0, 8, 10)")
        invalid("ReflectRange=(0, 8.5)")
    }

    fun testBlinkCompatibilityForms() {
        valid("Exposed(Window Feature1, Worker Feature2)")
        valid("Exposed(Window Feature)")
        invalid("Exposed()")
        invalid("Exposed(Window)")
        invalid("Exposed(Window Feature1, Worker)")
        invalid("Exposed(Window Feature1,)")
        valid("Reflect=class")
        valid("Reflect=readonly")
        invalid("Exposed=\"\"")
        invalid("Exposed=\"Window\"")
        invalid("Exposed=(\"Window\", \"Worker\")")
        invalid("Global=\"Window\"")
        invalid("Global=(\"Window\", \"Worker\")")
        invalid("PutForwards=\"value\"")
        invalid("LegacyWindowAlias=\"Alias\"")
        invalid("LegacyWindowAlias=(\"Alias1\", \"Alias2\")")
        invalid("Exposed=(Window, \"Worker\")")
        invalid("Global=(\"Window\", Worker)")
        invalid("SecureContext=\"anything\"") // Quoted syntax is not a blanket exception for known attributes.
    }

    fun testUnknownBrowserAttributesStayPermissive() {
        for (attribute in listOf("RuntimeEnabled=Feature", "Pref=\"feature.pref\"", "Unknown", "Unknown=17",
            "Unknown=1.5", "Unknown=(\"a\", \"b\")", "Unknown=(Nested, [Exposed], {SecureContext=Bad})",
            "Unknown=Factory(DOMString name)", "Unknown(Window Feature)", "Unknown=()", "Unknown=", "Unknown,")) valid(attribute)
    }

    fun testValidationAtEveryAttributePositionAndLocalRecovery() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            [Exposed] interface Example {
                [SameObject=Wrong] readonly attribute Example value;
                undefined run([Clamp=Wrong] long count);
                undefined more(sequence<[EnforceRange=Wrong] long> values);
            };
            interface After { undefined stillNamed(long arg); };
        """.trimIndent())
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR)
            .filter { it.description?.startsWith("Invalid form for") == true }
        assertSize(4, errors)
        val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
        assertTrue(ids.any { it.text == "After" && it.role == IdentifierRole.INTERFACE })
        assertTrue(ids.any { it.text == "stillNamed" && it.role == IdentifierRole.OPERATION })
    }

    fun testDiagnosticsUpdateAfterEditingAndSkipUnfinishedDelimiters() {
        myFixture.configureByText(WebIDLFileType.INSTANCE, "[Exposed] interface Example {};")
        assertSize(1, myFixture.doHighlighting(HighlightSeverity.ERROR))
        WriteCommandAction.runWriteCommandAction(project) {
            myFixture.editor.document.setText("[Exposed=Window] interface Example {};")
        }
        PsiDocumentManager.getInstance(project).commitDocument(myFixture.editor.document)
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        myFixture.configureByText(WebIDLFileType.INSTANCE, "[Exposed=(Window")
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR)
            .filter { it.description?.startsWith("Invalid form for") == true })
    }
}
