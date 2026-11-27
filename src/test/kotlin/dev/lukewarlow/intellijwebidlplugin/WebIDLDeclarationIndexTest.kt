package dev.lukewarlow.intellijwebidlplugin

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLDeclarationIndexTest : BasePlatformTestCase() {
    fun testIndexesDeclarationsButNotReferencesArgumentsCommentsOrStrings() {
        val keys = WebIDLDeclarationIndex.indexText("""
            [Exposed=(Window,Worker), Custom=({Data}, [Flags])] interface Element {
                attribute DOMString NotAType;
                undefined NotAnOperationType(long NotAnArgumentType);
            };
            dictionary Options { DOMString NotAMemberType = "interface StringType {};"; };
            interface mixin Extra {};
            namespace Tools {};
            callback Handler = undefined (Options options);
            callback interface Listener { undefined handle(Element element); };
            typedef [Clamp] octet SmallNumber;
            typedef (sequence<Element> or record<DOMString, Options>) ElementsOrOptions;
            enum Choice { "NotAType", "interface FakeType {};" };
            partial interface PartialOnly {};
            partial dictionary PartialOptions {};
            Element includes Extra;
            // interface CommentType {};
            /* dictionary CommentOptions {}; */
        """.trimIndent()).keys
        assertEquals(setOf("INTERFACE:Element", "DICTIONARY:Options", "MIXIN:Extra", "NAMESPACE:Tools",
            "CALLBACK:Handler", "CALLBACK_INTERFACE:Listener", "TYPEDEF:SmallNumber", "TYPEDEF:ElementsOrOptions", "ENUM:Choice",
            "PARTIAL_INTERFACE:PartialOnly", "PARTIAL_DICTIONARY:PartialOptions", "ATTRIBUTE:NotAType",
            "OPERATION:NotAnOperationType", "OPERATION:handle", "DICTIONARY_MEMBER:NotAMemberType", "INCLUDES_INTERFACE:Element",
            WebIDLDeclarationIndex.exposureKey("Window"), WebIDLDeclarationIndex.exposureKey("Worker")), keys)
    }

    fun testGlobalAliasKeysAreLimitedToPrimaryInterfaces() {
        val keys = WebIDLDeclarationIndex.indexText("""
            [Global=(Window,Worker)] interface Scope {};
            [Global=WrongNamespace] namespace Tools {};
            [Global=WrongPartial] partial interface Scope {};
            interface Members { [Global=WrongMember] attribute long value; };
            [Exposed(Window Feature)] interface ExposedOnly {};
        """.trimIndent()).keys.filter { it.startsWith("@global:") }.toSet()
        assertEquals(setOf(WebIDLDeclarationIndex.globalKey("Window"), WebIDLDeclarationIndex.globalKey("Worker"),
            WebIDLDeclarationIndex.globalKey("*")), keys)
    }
}
