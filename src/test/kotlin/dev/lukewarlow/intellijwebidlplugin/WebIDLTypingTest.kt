package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.CodeInsightSettings
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class WebIDLTypingTest : BasePlatformTestCase() {
    private var oldPairs = true
    override fun setUp() {
        super.setUp()
        oldPairs = CodeInsightSettings.getInstance().AUTOINSERT_PAIR_BRACKET
        CodeInsightSettings.getInstance().AUTOINSERT_PAIR_BRACKET = true
    }
    override fun tearDown() {
        try { CodeInsightSettings.getInstance().AUTOINSERT_PAIR_BRACKET = oldPairs }
        finally { super.tearDown() }
    }
    private fun typed(source: String, text: String, expected: String) {
        myFixture.configureByText(WebIDLFileType.INSTANCE, source)
        myFixture.type(text)
        myFixture.checkResult(expected)
    }

    fun testGenericTypePairsWithoutPrematureSemicolons() {
        for (name in listOf("sequence", "async_sequence", "FrozenArray", "ObservableArray", "Promise", "record"))
            typed("interface Example { $name<caret> run(); };", "<", "interface Example { $name<<caret>> run(); };")
        typed("interface Example { attribute sequence<caret> values; };", "<sequence<DOMString>>",
            "interface Example { attribute sequence<sequence<DOMString>><caret> values; };")
    }

    fun testMemberCollectionsReceiveClosingAngleAndSemicolon() {
        for (name in listOf("iterable", "async_iterable", "maplike", "setlike", "readonly maplike", "readonly setlike"))
            typed("interface Example { $name<caret> };", "<", "interface Example { $name<<caret>>; };")
        typed("interface Example { iterable<caret> };", "<sequence<DOMString>>;",
            "interface Example { iterable<sequence<DOMString>>;<caret> };")
        typed("interface Example { async_iterable<caret> };", "<DOMString>(optional long count = 0);",
            "interface Example { async_iterable<DOMString>(optional long count = 0);<caret> };")
    }

    fun testDefinitionBodiesReceiveTerminators() {
        for (kind in listOf("interface", "interface mixin", "dictionary", "namespace", "enum", "callback interface",
            "partial interface", "partial interface mixin", "partial dictionary", "partial namespace")) {
            typed("$kind Example <caret>", "{", "$kind Example {<caret>};")
            myFixture.type("};")
            myFixture.checkResult("$kind Example {};<caret>")
        }
    }

    fun testOperationsConstructorsAndCallbacksReceiveTerminators() {
        for (prefix in listOf("undefined run", "constructor", "static DOMString run", "getter DOMString"))
            typed("interface Example { $prefix<caret> };", "(", "interface Example { $prefix(<caret>); };")
        typed("callback Handler = undefined <caret>", "(", "callback Handler = undefined (<caret>);")
        typed("interface Example { undefined run<caret> };", "(long count);",
            "interface Example { undefined run(long count);<caret> };")
    }

    fun testExistingSemicolonsAreNotDuplicated() {
        typed("interface Example { undefined run<caret>; };", "(", "interface Example { undefined run(<caret>); };")
        typed("interface Example { iterable<caret>; };", "<", "interface Example { iterable<<caret>>; };")
        typed("interface Example <caret>;", "{", "interface Example {<caret>};")
    }

    fun testUnionTypesDefaultsAndAttributePayloadsDoNotGetTerminators() {
        typed("interface Example { <caret> run(); };", "(", "interface Example { (<caret>) run(); };")
        typed("interface Example { undefined run(<caret> value); };", "(", "interface Example { undefined run((<caret>) value); };")
        typed("callback Handler = <caret> ();", "(", "callback Handler = (<caret>) ();")
        typed("dictionary Options { object value = <caret>; };", "{", "dictionary Options { object value = {<caret>}; };")
        typed("[Custom=Factory<caret>] interface Example {};", "(", "[Custom=Factory(<caret>)] interface Example {};")
    }

    fun testCommentsStringsAndDisabledPairInsertion() {
        typed("// iterable<caret>", "<", "// iterable<<caret>")
        typed("dictionary Options { DOMString text = \"iterable<caret>\"; };", "<", "dictionary Options { DOMString text = \"iterable<<caret>\"; };")
        CodeInsightSettings.getInstance().AUTOINSERT_PAIR_BRACKET = false
        typed("interface Example { iterable<caret> };", "<", "interface Example { iterable<<caret> };")
        typed("interface Example <caret>", "{", "interface Example {<caret>")
    }

    fun testBackspaceRemovesGeneratedClosersAndTerminators() {
        for ((source, opener) in listOf("interface Example <caret>" to "{",
            "interface Example { undefined run<caret> };" to "(", "interface Example { iterable<caret> };" to "<")) {
            myFixture.configureByText(WebIDLFileType.INSTANCE, source)
            myFixture.type(opener)
            myFixture.performEditorAction("EditorBackSpace")
            myFixture.checkResult(source)
        }
    }
}
