package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLBrowserSyntaxTest : BasePlatformTestCase() {
    fun testInterfaceOperationsRequireParenthesesAndRecoverAtNextMember() {
        for (kind in listOf("interface", "partial interface", "interface mixin", "partial interface mixin", "namespace", "callback interface")) {
            val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
                $kind Example {
                    Promise<DOMString> fooooo;
                    long bare;
                    undefined following();
                };
            """.trimIndent())
            val errors = PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java)
            assertEquals(kind, 2, errors.size)
            assertTrue(errors.all { it.errorDescription == "Expected '(' after operation name" })
            val names = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
                .filter { it.role == IdentifierRole.OPERATION }.map { it.text }
            assertSameElements(names, "fooooo", "bare", "following")
        }
    }

    fun testParenthesesRequirementPreservesAttributesConstantsCollectionsAndDictionaryMembers() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Example {
                Promise<DOMString> fooooo();
                readonly attribute Promise<DOMString> pending;
                attribute DOMString text;
                const long VALUE = 1;
                stringifier;
                getter DOMString (unsigned long index);
                setter undefined (unsigned long index, DOMString value);
                iterable<DOMString>;
            };
            dictionary Options {
                DOMString text;
                sequence<DOMString> values;
                long count = 0;
            };
            partial dictionary Options { boolean enabled = false; };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
    }

    fun testBareGenericTypesAreErrorsWithoutLosingFollowingMembers() {
        for (name in listOf("sequence", "async_sequence", "FrozenArray", "ObservableArray", "Promise", "record")) {
            val file = myFixture.configureByText(WebIDLFileType.INSTANCE, "dictionary Options { $name foo; long following; };")
            val errors = PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java)
            assertTrue("Missing generic-argument error for $name", errors.any { it.errorDescription == "Expected '<' and type arguments after $name" })
            val members = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java).filter { it.role == IdentifierRole.DICTIONARY_MEMBER }
            assertSameElements(members.map { it.text }, "foo", "following")
        }
    }

    fun testBuiltInGenericArgumentCountsAndNestedTypes() {
        val valid = listOf(
            "typedef sequence<DOMString> Strings;", "typedef async_sequence<long> Values;",
            "typedef FrozenArray<long> Values;", "typedef ObservableArray<long> Values;",
            "typedef Promise<undefined> Result;", "typedef record<DOMString, long> Mapping;",
            "typedef sequence<FrozenArray<record<DOMString, Promise<long>>>> Nested;",
            "interface Example { iterable<DOMString>; };", "interface Example { iterable<DOMString, long>; };",
            "interface Example { async_iterable<DOMString>; };", "interface Example { async_iterable<DOMString, long>; };",
            "interface Example { maplike<DOMString, long>; };", "interface Example { readonly setlike<DOMString>; };",
            "typedef BrowserGeneric<long, DOMString, boolean> Extension;",
        )
        for (source in valid) {
            val file = myFixture.configureByText(WebIDLFileType.INSTANCE, source)
            assertEmpty(source, PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        }
        val invalid = listOf(
            "typedef sequence<long, boolean> Invalid;", "typedef async_sequence<long, boolean> Invalid;",
            "typedef FrozenArray<long, boolean> Invalid;", "typedef ObservableArray<long, boolean> Invalid;",
            "typedef Promise<long, boolean> Invalid;", "typedef record<DOMString> Invalid;",
            "typedef record<DOMString, long, boolean> Invalid;", "typedef sequence<> Invalid;",
            "interface Example { iterable; };", "interface Example { async_iterable; };",
            "interface Example { maplike<DOMString>; };", "interface Example { setlike<long, boolean>; };",
            "interface Example { async_iterable<long, boolean, DOMString>; };",
        )
        for (source in invalid) {
            val file = myFixture.configureByText(WebIDLFileType.INSTANCE, source)
            assertTrue(source, PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java).isNotEmpty())
        }
    }

    fun testGeckoUtf8StringIsABuiltinTypeWithoutReservingMemberNames() {
        myFixture.enableInspections(WebIDLReferenceInspection())
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Uses {
                attribute UTF8String text;
                UTF8String process(UTF8String value);
                attribute DOMString UTF8String;
            };
        """.trimIndent())
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
        assertFalse(ids.any { it.role == IdentifierRole.TYPE_REFERENCE && it.text == "UTF8String" })
        assertTrue(ids.any { it.role == IdentifierRole.ATTRIBUTE && it.text == "UTF8String" })
    }
    fun testObsoleteAsyncIterableSpellingIsRejected() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, "interface Example { async iterable<DOMString>; };")
        assertNotEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
    }

    fun testGeckoAnonymousLegacyCallerWithUnionReturnType() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Collection {
                legacycaller (Collection or DOMString)? (optional DOMString name);
                undefined following();
            };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
        assertFalse(ids.any { it.role == IdentifierRole.TYPE_REFERENCE && it.text == "legacycaller" })
        assertTrue(ids.any { it.role == IdentifierRole.ARGUMENT && it.text == "name" })
        assertTrue(ids.any { it.role == IdentifierRole.OPERATION && it.text == "following" })
    }
    fun testAsyncIsAnIdentifierIncludingInTypePositionsAndWordIndex() {
        val lexer = WebIDLLexerProvider()
        lexer.start("async")
        assertEquals(WebIDLElementTypes.tokenTypeMap[WebIDLTokens.Identifier], lexer.tokenType)
        assertTrue("async" in WebIDLSymbolIndex.indexText("interface async {};"))
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface async {};
            interface Uses { async run(async value); async_iterable<DOMString>; };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val refs = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java).filter { it.role == IdentifierRole.TYPE_REFERENCE }
        assertSize(2, refs)
        assertTrue(refs.all { it.reference!!.resolve()!!.text == "async" })
    }
    fun testKeywordMemberAndArgumentNamesFromBrowserIdl() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Script {
                attribute boolean async;
                undefined open(DOMString method, DOMString url, optional boolean async = true);
                undefined test(optional record<DOMString, long>? record = null, optional object object = {});
                async_iterable<DOMString>;
            };
            dictionary Options { boolean async; };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
        assertSameElements(ids.filter { it.text == "async" }.map { it.role }, IdentifierRole.ATTRIBUTE, IdentifierRole.ARGUMENT, IdentifierRole.DICTIONARY_MEMBER)
        assertSameElements(ids.filter { it.role == IdentifierRole.ARGUMENT }.map { it.text }, "method", "url", "async", "record", "object")
    }

    fun testGeckoCallbackConstructorsHaveNamedTypesAndArguments() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, """
            callback constructor ProcessorConstructor = object (object options);
            interface Registry { undefined register(ProcessorConstructor ctor); };
        """.trimIndent())
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
        assertEquals(IdentifierRole.CALLBACK, ids.first().role)
        assertEquals("ProcessorConstructor", ids.first().text)
        assertNotNull(ids.single { it.role == IdentifierRole.TYPE_REFERENCE }.reference!!.resolve())
    }

    fun testForwardDeclarationsResolveWithoutDuplicateErrorsAndPreferFullDefinitions() {
        myFixture.enableInspections(WebIDLReferenceInspection(), WebIDLDuplicateDeclarationInspection())
        val full = myFixture.addFileToProject("principal.webidl", "interface Principal {};")
        myFixture.configureByText(WebIDLFileType.INSTANCE, """
            interface Principal;
            interface NativeOnly;
            interface NativeOnly;
            interface Uses { attribute Principal principal; undefined run(NativeOnly value); };
        """.trimIndent())
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        val ids = PsiTreeUtil.findChildrenOfType(myFixture.file, WebIDLPsiIdentifier::class.java)
        val target = ids.first { it.role == IdentifierRole.TYPE_REFERENCE }.reference!!.resolve()!!
        assertEquals(full, target.containingFile)
        assertEquals(target, ids.first().reference!!.resolve())
        assertNotNull(ids.last { it.role == IdentifierRole.TYPE_REFERENCE }.reference!!.resolve())
        assertNull(ids.first { it.text == "NativeOnly" }.reference!!.resolve())
    }

    fun testForwardDeclarationsFollowFullTypeRename() {
        val full = myFixture.addFileToProject("principal.webidl", "interface Principal {};")
        val uses = myFixture.addFileToProject("uses.webidl", "interface Principal; interface Uses { attribute Principal value; };")
        myFixture.configureFromExistingVirtualFile(full.virtualFile)
        myFixture.renameElement(PsiTreeUtil.findChildOfType(full, WebIDLPsiIdentifier::class.java)!!, "Renamed")
        assertEquals("interface Renamed; interface Uses { attribute Renamed value; };", uses.text)
    }
}
