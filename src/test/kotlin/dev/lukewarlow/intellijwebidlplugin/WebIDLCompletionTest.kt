package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.CodeInsightSettings
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLCompletionTest : BasePlatformTestCase() {
    private var autocomplete = false
    override fun setUp() {
        super.setUp()
        autocomplete = CodeInsightSettings.getInstance().AUTOCOMPLETE_ON_CODE_COMPLETION
        CodeInsightSettings.getInstance().AUTOCOMPLETE_ON_CODE_COMPLETION = false
    }

    override fun tearDown() {
        try { CodeInsightSettings.getInstance().AUTOCOMPLETE_ON_CODE_COMPLETION = autocomplete }
        finally { super.tearDown() }
    }

    private fun complete(source: String): List<String> {
        myFixture.configureByText(WebIDLFileType.INSTANCE, source)
        return myFixture.completeBasic()?.map { it.lookupString }.orEmpty()
    }

    private fun accept(source: String, suggestion: String, completionChar: Char = '\n') {
        assertContainsElements(complete(source), suggestion)
        myFixture.lookup.currentItem = myFixture.lookupElements!!.single { it.lookupString == suggestion }
        myFixture.finishLookup(completionChar)
    }

    fun testGenericTypeCompletionInsertsAnglesWithoutAStatementTerminator() {
        for ((prefix, name) in listOf("seq" to "sequence", "async_s" to "async_sequence", "Fro" to "FrozenArray",
            "Obs" to "ObservableArray", "Pro" to "Promise", "rec" to "record")) {
            accept("dictionary Options { $prefix<caret> value; };", name)
            myFixture.checkResult("dictionary Options { $name<<caret>> value; };")
        }
        accept("typedef sequence<rec<caret>> Alias;", "record")
        myFixture.checkResult("typedef sequence<record<<caret>>> Alias;")
        accept("dictionary Options { seq<caret><DOMString> value; };", "sequence")
        myFixture.checkResult("dictionary Options { sequence<<caret>DOMString> value; };")
        accept("dictionary Options { seq<caret> value; };", "sequence", '<')
        myFixture.checkResult("dictionary Options { sequence<<caret>> value; };")
    }

    fun testCollectionCompletionInsertsTypeSlotAndTerminator() {
        for ((prefix, name) in listOf("set" to "setlike", "map" to "maplike", "ite" to "iterable", "async_i" to "async_iterable")) {
            accept("interface Example { $prefix<caret> };", name)
            myFixture.checkResult("interface Example { $name<<caret>>; };")
            myFixture.type("DOMString>;")
            myFixture.checkResult("interface Example { $name<DOMString>;<caret> };")
        }
        accept("interface Example { readonly set<caret> };", "setlike")
        myFixture.checkResult("interface Example { readonly setlike<<caret>>; };")
    }

    fun testCollectionCompletionReusesExistingSyntax() {
        accept("interface Example { set<caret>; };", "setlike")
        myFixture.checkResult("interface Example { setlike<<caret>>; };")
        accept("interface Example { set<caret><DOMString>; };", "setlike")
        myFixture.checkResult("interface Example { setlike<<caret>DOMString>; };")
        accept("interface Example { async_i<caret><DOMString>(optional long count = 0); };", "async_iterable")
        myFixture.checkResult("interface Example { async_iterable<<caret>DOMString>(optional long count = 0); };")
    }

    fun testCollectionCompletionAcceptsSpaceAndOpeningAngleWithoutDuplicates() {
        for (char in listOf(' ', '<')) {
            accept("interface Example { set<caret> };", "setlike", char)
            myFixture.checkResult("interface Example { setlike<<caret>>; };")
        }
    }

    fun testDeclarationKeywordCompletionAddsOneTrailingSpace() {
        for ((prefix, name) in listOf("inter" to "interface", "typ" to "typedef", "dict" to "dictionary",
            "nam" to "namespace", "enu" to "enum", "call" to "callback", "inter" to "interface mixin")) {
            accept("$prefix<caret>", name)
            myFixture.checkResult("$name <caret>")
        }
        accept("partial inter<caret>", "interface")
        myFixture.checkResult("partial interface <caret>")
        accept("interface mi<caret>", "mixin")
        myFixture.checkResult("interface mixin <caret>")
        accept("inter<caret> Existing {};", "interface")
        myFixture.checkResult("interface <caret>Existing {};")
        accept("typ<caret>", "typedef", ' ')
        myFixture.checkResult("typedef <caret>")
        accept("interface Example { read<caret> };", "readonly")
        myFixture.checkResult("interface Example { readonly <caret>};")
    }

    fun testBuiltinRanksAboveMatchingProjectTypesAndInsertsCorrectly() {
        myFixture.addFileToProject("types.webidl", "interface DOMException {}; dictionary DOMOptions {};")
        val names = complete("interface Example { readonly attribute DOM<caret> value; };")
        assertContainsElements(names, "DOMString", "DOMException", "DOMOptions")
        assertEquals("DOMString", names.first())
        assertEquals(1, names.count { it == "DOMString" })
        myFixture.lookup.currentItem = myFixture.lookupElements!!.single { it.lookupString == "DOMString" }
        myFixture.finishLookup('\n')
        assertEquals("interface Example { readonly attribute DOMString value; };", myFixture.editor.document.text)
    }

    fun testTypesInAllTypePositions() {
        myFixture.addFileToProject("types.webidl", "interface DOMException {};")
        for (source in listOf(
            "interface Example { attribute DOM<caret> value; };",
            "interface Example { DOM<caret> run(); };",
            "interface Example { undefined run(DOM<caret> value); };",
            "interface Example { undefined run(optional DOM<caret> value); };",
            "interface Example { undefined run(long first, DOM<caret> second); };",
            "interface Example { constructor(DOM<caret> value); };",
            "dictionary Options { DOM<caret> value; };",
            "dictionary Options { required DOM<caret> value; };",
            "typedef DOM<caret> Alias;",
            "callback Handler = DOM<caret> (long value);",
            "callback Handler = undefined (DOM<caret> value);",
            "interface Example { attribute sequence<DOM<caret>> values; };",
            "interface Example { attribute record<DOMString, DOM<caret>> values; };",
            "interface Example { attribute (DOM<caret> or long) value; };",
            "interface Example { attribute (long or DOM<caret>) value; };",
            "typedef sequence<([Clamp] long or DOM<caret>)> Values;",
            "interface Example { [SameObject] readonly attribute DOM<caret> value; };",
        )) {
            assertContainsElements("Completion in $source", complete(source), "DOMString", "DOMException")
        }
    }

    fun testEmptyTypePositionsAndQualifiers() {
        assertContainsElements(complete("interface Example { attribute <caret> value; };"), "DOMString", "sequence")
        assertContainsElements(complete("interface Example { undefined run(<caret> value); };"), "DOMString", "long")
        assertContainsElements(complete("typedef sequence<<caret>> Values;"), "DOMString", "long")
        assertSameElements(complete("interface Example { attribute unsigned <caret> value; };"), "short", "long", "long long")
        assertSameElements(complete("interface Example { attribute unrestricted <caret> value; };"), "float", "double")
    }

    fun testOnlyPrimaryTypeDeclarationsAreSuggested() {
        myFixture.addFileToProject("declarations.webidl", """
            interface CandidateInterface {};
            callback interface CandidateListener { undefined handle(); };
            dictionary CandidateOptions {};
            enum CandidateEnum { "x" };
            typedef long CandidateAlias;
            callback CandidateCallback = undefined ();
            interface mixin CandidateMixin {};
            namespace CandidateNamespace {};
            partial interface CandidateMissing {};
            interface Other { const long CandidateConstant = 1; undefined CandidateOperation(long CandidateArgument); };
            dictionary OtherOptions { long CandidateMember; };
            // interface CandidateComment {};
            enum OtherEnum { "CandidateString" };
        """.trimIndent())
        assertSameElements(complete("interface Example { attribute Candidate<caret> value; };"),
            "CandidateInterface", "CandidateListener", "CandidateOptions", "CandidateEnum", "CandidateAlias", "CandidateCallback")
    }

    fun testCurrentFileAndCommittedEditsAreIncluded() {
        assertContainsElements(complete("interface LocalType {}; interface Uses { attribute Local<caret> value; };"), "LocalType")
        val file = myFixture.addFileToProject("changed.webidl", "interface ChangedOld {};")
        assertContainsElements(complete("typedef Changed<caret> Alias;"), "ChangedOld")
        val document = PsiDocumentManager.getInstance(project).getDocument(file)!!
        WriteCommandAction.runWriteCommandAction(project) { document.setText("interface ChangedNew {};") }
        PsiDocumentManager.getInstance(project).commitDocument(document)
        val names = complete("typedef Changed<caret> Alias;")
        assertContainsElements(names, "ChangedNew")
        assertDoesntContain(names, "ChangedOld")
    }

    fun testInheritanceAndIncludesFilterDeclarationKindsAndExcludeSelf() {
        myFixture.addFileToProject("declarations.webidl", """
            interface CandidateParent {};
            interface mixin CandidateMixin {};
            dictionary CandidateOptions {};
            namespace CandidateNamespace {};
            callback interface CandidateCallback {};
        """.trimIndent())
        assertSameElements(complete("interface CandidateSelf : Candidate<caret> {};"), "CandidateParent")
        assertSameElements(complete("dictionary CandidateSelf : Candidate<caret> {};"), "CandidateOptions")
        assertSameElements(complete("interface Example {}; Example includes Candidate<caret>;"), "CandidateMixin")
        assertSameElements(complete("Candidate<caret> includes CandidateMixin;"), "CandidateParent")
        assertSameElements(complete("partial interface Candidate<caret> {};"), "CandidateParent")
        assertSameElements(complete("partial interface mixin Candidate<caret> {};"), "CandidateMixin")
    }

    fun testStandardAttributesAtDefinitionMemberArgumentAndTypePositions() {
        for (source in listOf(
            "[<caret>] interface Example {};",
            "[Exposed=Window, <caret>] interface Example {};",
            "interface Example { [<caret>] attribute long value; };",
            "interface Example { undefined run([<caret>] long value); };",
            "typedef sequence<[<caret>] long> Values;",
        )) assertContainsElements(complete(source), "Exposed", "AllowShared", "CEReactions", "ReflectRange", "Serializable")
        assertSameElements(complete("[Sec<caret>] interface Example {};"), "SecureContext")
        assertEmpty(complete("[Reflect=<caret>] interface Example {};"))
        assertEmpty(complete("[Custom=(Nested, <caret>)] interface Example {};"))
    }

    fun testExposedCompletesAliasesAndAvoidsDuplicates() {
        myFixture.addFileToProject("globals.webidl", """
            [Global=Window] interface BrowserWindow {};
            [Global=(Worker, DedicatedWorker)] interface DedicatedScope {};
            [Global=(Worker, SharedWorker)] interface SharedScope {};
            interface WorkerUnrelated {};
        """.trimIndent())
        assertSameElements(complete("[Exposed=<caret>] interface Example {};"), "Window", "Worker", "DedicatedWorker", "SharedWorker", "*")
        // Keep IntelliJ's camel-hump matching (Wo also matches DedicatedWorker).
        assertSameElements(complete("[Exposed=Wo<caret>] interface Example {};"), "Worker", "DedicatedWorker", "SharedWorker")
        assertSameElements(complete("[Exposed=(Window, <caret>)] interface Example {};"), "Worker", "DedicatedWorker", "SharedWorker")
        assertSameElements(complete("[Global=LocalGlobal] interface Scope {}; [Exposed=Local<caret>] interface Example {};"), "LocalGlobal")
        assertEmpty(complete("[Global=<caret>] interface Example {};"))
    }

    fun testBlinkConditionalExposure() {
        myFixture.addFileToProject("globals.webidl", "[Global=(Window, Worker)] interface Scope {};")
        assertSameElements(complete("[Exposed(<caret> Feature)] interface Example {};"), "Window", "Worker")
        assertSameElements(complete("[Exposed(Window Feature1, <caret> Feature2)] interface Example {};"), "Worker")
        assertEmpty(complete("[Exposed(Window <caret>)] interface Example {};"))
    }

    fun testKeywordsStillWorkAndRespectMemberKinds() {
        assertContainsElements(complete("<caret>"), "interface", "dictionary", "typedef")
        assertContainsElements(complete("partial <caret>"), "interface", "interface mixin", "dictionary", "namespace")
        assertContainsElements(complete("interface Example { read<caret> };"), "readonly")
        assertContainsElements(complete("interface Example { [CEReactions] read<caret> };"), "readonly")
        assertContainsElements(complete("interface Example { static read<caret> };"), "readonly")
        assertContainsElements(complete("interface Example { readonly <caret> };"), "attribute", "maplike", "setlike")
        val dictionary = complete("dictionary Options { <caret> };")
        assertContainsElements(dictionary, "required", "DOMString")
        assertDoesntContain(dictionary, "attribute", "constructor")
    }

    fun testNoTypeCompletionInNamesDefaultsCommentsOrStrings() {
        for (source in listOf(
            "interface Example { attribute DOMString DOM<caret>; };",
            "interface Example { undefined DOM<caret>(); };",
            "interface Example { undefined run(long DOM<caret>); };",
            "dictionary Options { long DOM<caret>; };",
            "interface DOM<caret> {};",
            "interface Example { undefined run(optional long value = DOM<caret>); };",
            "// DOM<caret>",
            "/* DOM<caret> */",
            "enum Choice { \"DOM<caret>\" };",
        )) assertDoesntContain(complete(source), "DOMString")
    }

    fun testBuiltinAndLocalCompletionRemainAvailableDuringIndexing() {
        com.intellij.testFramework.DumbModeTestUtils.runInDumbModeSynchronously(project) {
            val names = complete("interface DOMLocal {}; interface Uses { attribute DOM<caret> value; };")
            assertContainsElements(names, "DOMString", "DOMLocal")
            assertSameElements(complete("[Sec<caret>] interface Uses {};"), "SecureContext")
        }
    }
}
