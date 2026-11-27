package dev.lukewarlow.intellijwebidlplugin

import com.intellij.application.options.CodeStyleAbstractConfigurable
import com.intellij.application.options.TabbedLanguageCodeStylePanel
import com.intellij.psi.codeStyle.*

class WebIDLCodeStyleSettingsProvider : LanguageCodeStyleSettingsProvider() {
    override fun getLanguage() = WebIDLLanguage
    override fun getConfigurableDisplayName() = "WebIDL"
    override fun customizeDefaults(common: CommonCodeStyleSettings, indent: CommonCodeStyleSettings.IndentOptions) {
        indent.INDENT_SIZE = 4
        indent.CONTINUATION_INDENT_SIZE = 8
        indent.TAB_SIZE = 4
        common.METHOD_PARAMETERS_WRAP = CommonCodeStyleSettings.WRAP_AS_NEEDED
    }

    override fun customizeSettings(consumer: CodeStyleSettingsCustomizable, settingsType: SettingsType) {
        when (settingsType) {
            SettingsType.SPACING_SETTINGS -> consumer.showStandardOptions(
                "SPACE_AROUND_ASSIGNMENT_OPERATORS", "SPACE_BEFORE_COMMA", "SPACE_AFTER_COMMA")
            SettingsType.WRAPPING_AND_BRACES_SETTINGS -> {
                consumer.showStandardOptions("RIGHT_MARGIN", "KEEP_LINE_BREAKS", "METHOD_PARAMETERS_WRAP")
                consumer.renameStandardOption("METHOD_PARAMETERS_WRAP", "Delimited lists")
            }
            SettingsType.BLANK_LINES_SETTINGS -> consumer.showStandardOptions("KEEP_BLANK_LINES_IN_CODE", "KEEP_BLANK_LINES_IN_DECLARATIONS")
            else -> Unit
        }
    }

    override fun createConfigurable(settings: CodeStyleSettings, modelSettings: CodeStyleSettings): CodeStyleConfigurable =
        object : CodeStyleAbstractConfigurable(settings, modelSettings, "WebIDL") {
            override fun createPanel(settings: CodeStyleSettings) =
                object : TabbedLanguageCodeStylePanel(WebIDLLanguage, currentSettings, settings) {}
        }

    override fun getCodeSample(settingsType: SettingsType) = """
        [Exposed=(Window, Worker)]
        interface Example : EventTarget {
            constructor(DOMString name, optional sequence<DOMString> values = []);
            [CEReactions] attribute DOMString title;
            undefined run(optional (DOMString or long) value);
        };

        dictionary Options {
            boolean enabled = true;
        };
    """.trimIndent()
}
