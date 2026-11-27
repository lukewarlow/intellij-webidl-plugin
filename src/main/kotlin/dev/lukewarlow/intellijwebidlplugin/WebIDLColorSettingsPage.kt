package dev.lukewarlow.intellijwebidlplugin

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class WebIDLColorSettingsPage : ColorSettingsPage {

    override fun getDisplayName(): String = "Web IDL"

    override fun getIcon(): Icon? = WebIDLIcons.LOGO

    override fun getHighlighter(): SyntaxHighlighter = WebIDLSyntaxHighlighter()

    override fun getAdditionalHighlightingTagToDescriptorMap(): Map<String, TextAttributesKey>? =
        mapOf(
            "keyword" to WebIDLSyntaxHighlightingColors.KEYWORD,
            "type" to WebIDLSyntaxHighlightingColors.TYPE,
            "field" to WebIDLSyntaxHighlightingColors.FIELD,
            "operation" to WebIDLSyntaxHighlightingColors.OPERATION,
            "parameter" to WebIDLSyntaxHighlightingColors.PARAMETER,
            "extended_attribute" to WebIDLSyntaxHighlightingColors.EXTENDED_ATTRIBUTE,
            "global" to WebIDLSyntaxHighlightingColors.GLOBAL,
            "string" to WebIDLSyntaxHighlightingColors.STRING,
            "number" to WebIDLSyntaxHighlightingColors.NUMBER,
            "line_comment" to WebIDLSyntaxHighlightingColors.LINE_COMMENT,
            "block_comment" to WebIDLSyntaxHighlightingColors.BLOCK_COMMENT,
            "identifier" to WebIDLSyntaxHighlightingColors.IDENTIFIER,
            "braces" to WebIDLSyntaxHighlightingColors.BRACES,
            "brackets" to WebIDLSyntaxHighlightingColors.BRACKETS,
            "parentheses" to WebIDLSyntaxHighlightingColors.PARENTHESES,
            "semicolon" to WebIDLSyntaxHighlightingColors.SEMICOLON,
            "operator_sign" to WebIDLSyntaxHighlightingColors.OPERATORS,
            "comma" to WebIDLSyntaxHighlightingColors.COMMA,
            "constant" to WebIDLSyntaxHighlightingColors.CONSTANT,
        )

    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = arrayOf(
        AttributesDescriptor("Braces and Operators//Braces", WebIDLSyntaxHighlightingColors.BRACES),
        AttributesDescriptor("Braces and Operators//Brackets", WebIDLSyntaxHighlightingColors.BRACKETS),
        AttributesDescriptor("Braces and Operators//Generic brackets", WebIDLSyntaxHighlightingColors.GENERIC_BRACKETS),
        AttributesDescriptor("Braces and Operators//Colon", WebIDLSyntaxHighlightingColors.COLON),
        AttributesDescriptor("Braces and Operators//Comma", WebIDLSyntaxHighlightingColors.COMMA),
        AttributesDescriptor("Braces and Operators//Parentheses", WebIDLSyntaxHighlightingColors.PARENTHESES),
        AttributesDescriptor("Braces and Operators//Semicolon", WebIDLSyntaxHighlightingColors.SEMICOLON),
        AttributesDescriptor("Braces and Operators//Operator sign", WebIDLSyntaxHighlightingColors.OPERATORS),
        AttributesDescriptor("Comments//Block comment", WebIDLSyntaxHighlightingColors.BLOCK_COMMENT),
        AttributesDescriptor("Comments//Line comment", WebIDLSyntaxHighlightingColors.LINE_COMMENT),
        AttributesDescriptor("Identifiers//Constant", WebIDLSyntaxHighlightingColors.CONSTANT),
        AttributesDescriptor("Identifiers//Attribute or dictionary member", WebIDLSyntaxHighlightingColors.FIELD),
        AttributesDescriptor("Identifiers//Operation", WebIDLSyntaxHighlightingColors.OPERATION),
        AttributesDescriptor("Identifiers//Argument", WebIDLSyntaxHighlightingColors.PARAMETER),
        AttributesDescriptor("Identifiers//Extended attribute", WebIDLSyntaxHighlightingColors.EXTENDED_ATTRIBUTE),
        AttributesDescriptor("Identifiers//Global name", WebIDLSyntaxHighlightingColors.GLOBAL),
        AttributesDescriptor("Identifiers//Default", WebIDLSyntaxHighlightingColors.IDENTIFIER),
        AttributesDescriptor("Keyword", WebIDLSyntaxHighlightingColors.KEYWORD),
        AttributesDescriptor("Number", WebIDLSyntaxHighlightingColors.NUMBER),
        AttributesDescriptor("String", WebIDLSyntaxHighlightingColors.STRING),
        AttributesDescriptor("Types//Named or generic type", WebIDLSyntaxHighlightingColors.TYPE),
        AttributesDescriptor("Types//Primitive type", WebIDLSyntaxHighlightingColors.PRIMITIVE_TYPE),
        AttributesDescriptor("Boolean or null literal", WebIDLSyntaxHighlightingColors.LITERAL),
        AttributesDescriptor("Bad character", WebIDLSyntaxHighlightingColors.BAD_CHARACTER),
    )

    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY

    override fun getDemoText(): @NonNls String = """
// Global names and extended attributes
[<extended_attribute>Global</extended_attribute>=<global>Window</global>, <extended_attribute>Exposed</extended_attribute>=<global>Window</global>]
interface <type>Window</type> {};

[<extended_attribute>Exposed</extended_attribute>=<global>Window</global>]
interface <type>URL</type> {
    constructor(optional (sequence<sequence<USVString>> or record<USVString, USVString> or USVString) <parameter>init</parameter> = "");
    const unsigned short <constant>defaultPort</constant> = 443;
    [<extended_attribute>CEReactions</extended_attribute>, <extended_attribute>Reflect</extended_attribute>]
    attribute USVString <field>href</field>;
    readonly attribute <type>URL</type>? <field>parent</field>;
    undefined <operation>update</operation>(optional <type>Options</type> <parameter>options</parameter> = {});
    Promise<USVString> <operation>read</operation>();
    stringifier;
};

/* Dictionary members and literal values */
dictionary <type>Options</type> {
    boolean <field>enabled</field> = true;
    boolean <field>cached</field> = false;
    <type>URL</type>? <field>base</field> = null;
    unrestricted double <field>maximum</field> = Infinity;
    unrestricted double <field>minimum</field> = -Infinity;
    unrestricted double <field>unknown</field> = NaN;
    sequence<DOMString> <field>headers</field> = [];
    long <field>offset</field> = -1;
    double <field>ratio</field> = 0.5;
};

interface <type>ChildURL</type> : <type>URL</type> {};
partial interface <type>URL</type> {
    undefined <operation>append</operation>(DOMString... <parameter>values</parameter>);
};
interface mixin <type>Named</type> { readonly attribute DOMString <field>name</field>; };
<type>URL</type> includes <type>Named</type>;

typedef (DOMString or <type>URL</type>) <type>URLInput</type>;
enum <type>Mode</type> { "read", "write" };
callback <type>Handler</type> = undefined (<type>URL</type> <parameter>value</parameter>);

interface <type>Headers</type> { readonly maplike<ByteString, ByteString>; };
interface <type>Features</type> { readonly setlike<DOMString>; };
interface <type>Entries</type> { iterable<DOMString>; };
interface <type>Events</type> { async_iterable<DOMString>; };
    """.trimIndent()
}
