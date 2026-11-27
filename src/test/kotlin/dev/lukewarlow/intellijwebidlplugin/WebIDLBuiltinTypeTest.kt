package dev.lukewarlow.intellijwebidlplugin

import com.intellij.openapi.paths.WebReference
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLBuiltinTypeTest : BasePlatformTestCase() {
    private fun parse(source: String) = myFixture.configureByText(WebIDLFileType.INSTANCE, source).also {
        assertEmpty(PsiTreeUtil.findChildrenOfType(it, PsiErrorElement::class.java))
    }

    fun testAllStandardBuiltinsHaveNavigableSpecTargets() {
        assertSameElements(WebIDLBuiltinTypes.specUrls.keys,
            WebIDLPsiParser.builtinTypes - WebIDLPsiParser.browserBuiltinTypes + setOf(
                "unsigned short", "unsigned long", "long long", "unsigned long long", "unrestricted float", "unrestricted double"))
        for ((name, url) in WebIDLBuiltinTypes.specUrls) {
            val arguments = WebIDLGenericTypes.arities[name]?.first?.let { count ->
                (1..count).joinToString(", ", "<", ">") { "DOMString" }
            }.orEmpty()
            val source = if (name in WebIDLGenericTypes.collectionArities) "interface Example { $name$arguments; };"
                else "interface Example { $name$arguments run(); };"
            val file = parse(source)
            val builtin = PsiTreeUtil.findChildrenOfType(file, WebIDLBuiltinType::class.java).first()
            assertEquals(name, builtin.text)
            for (word in webIDLTokens(name)) {
                val offset = builtin.textOffset + word.start
                val reference = file.findReferenceAt(offset) as WebReference
                assertEquals(name, url, reference.url)
                assertTrue(name, (reference.resolve() as Navigatable).canNavigate())
                assertSize(1, WebIDLDocumentationTargetProvider().documentationTargets(file, offset))
            }
        }
    }

    fun testCompoundTypesUseSpecificDefinitionsAcrossTrivia() {
        val file = parse("""
            interface Example {
                attribute unsigned /* note */ long
                    long count;
                attribute unrestricted double value;
            };
        """.trimIndent())
        val types = PsiTreeUtil.findChildrenOfType(file, WebIDLBuiltinType::class.java).toList()
        assertEquals("https://webidl.spec.whatwg.org/#idl-unsigned-long-long", types[0].specUrl)
        assertEquals("https://webidl.spec.whatwg.org/#idl-unrestricted-double", types[1].specUrl)
        for (word in listOf("unsigned", "long", "unrestricted", "double")) {
            for (match in Regex("\\b$word\\b").findAll(file.text)) {
                val reference = file.findReferenceAt(match.range.first) as WebReference
                assertEquals(if (word in setOf("unsigned", "long")) types[0].specUrl else types[1].specUrl, reference.url)
            }
        }
        val commentOffset = file.text.indexOf("note")
        assertNull(file.findReferenceAt(commentOffset))
        assertEmpty(WebIDLDocumentationTargetProvider().documentationTargets(file, commentOffset))
    }

    fun testNestedTypesAndAllTypePositions() {
        val file = parse("""
            interface Example {
                constructor(optional (sequence<sequence<USVString>> or record<USVString, USVString> or USVString) init = "");
                readonly attribute FrozenArray<DOMString> names;
                Promise<USVString> read(optional async_sequence<DOMString> input);
                const unsigned short defaultPort = 443;
            };
            typedef ObservableArray<ByteString> Names;
            dictionary Options { boolean enabled = true; };
            callback Handler = undefined (ArrayBuffer value);
        """.trimIndent())
        val expected = listOf("sequence", "sequence", "USVString", "record", "USVString", "USVString", "USVString",
            "FrozenArray", "DOMString", "Promise", "USVString", "async_sequence", "DOMString", "unsigned short",
            "ObservableArray", "ByteString", "boolean", "undefined", "ArrayBuffer")
        val types = PsiTreeUtil.findChildrenOfType(file, WebIDLBuiltinType::class.java)
        assertEquals(expected, types.map { it.text })
        assertTrue(types.all { file.findReferenceAt(it.textOffset) is WebReference })
        val promise = types.single { it.text == "Promise" }
        assertEquals("https://webidl.spec.whatwg.org/#idl-promise", promise.specUrl)
        val asyncSequence = types.single { it.text == "async_sequence" }
        assertEquals("https://webidl.spec.whatwg.org/#idl-async-iterable-type", asyncSequence.specUrl)
    }

    fun testNamesPayloadsCommentsStringsAndBrowserBuiltinsAreNotSpecLinks() {
        val file = parse("""
            // sequence<DOMString>
            [BrowserExtra=(DOMString, sequence, object)]
            interface Example {
                undefined run(object object, record<DOMString, long> record);
                undefined iterable();
                UTF8String encode(UTF8String input);
                undefined accept(optional DOMString text = "USVString");
                attribute CustomType custom;
            };
            interface CustomType {};
        """.trimIndent())
        val types = PsiTreeUtil.findChildrenOfType(file, WebIDLBuiltinType::class.java)
        assertTrue(types.filter { it.text == "UTF8String" }.all { it.reference == null && it.references.isEmpty() })
        val named = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
        for (member in named.filter { it.role in WebIDLPsiIdentifier.MEMBER_DECLARATIONS }) {
            assertNull(file.findReferenceAt(member.textOffset))
        }
        for (snippet in listOf("// sequence", "(DOMString, sequence", "\"USVString\"")) {
            val offset = file.text.indexOf(snippet) + 3
            assertFalse(file.findReferenceAt(offset) is WebReference)
        }
        val custom = named.single { it.role == IdentifierRole.TYPE_REFERENCE }
        assertFalse(custom.reference is WebReference)
        assertEquals("CustomType", custom.reference!!.resolve()!!.text)
    }

    fun testUnfinishedGenericsKeepTheirSpecLink() {
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, "interface Example { sequence<")
        assertNotEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val offset = file.text.indexOf("sequence")
        assertEquals("https://webidl.spec.whatwg.org/#idl-sequence", (file.findReferenceAt(offset) as WebReference).url)
    }
}
