package dev.lukewarlow.intellijwebidlplugin

/** Stable token IDs shared by the lexer and editor features. */
object WebIDLTokens {
    const val Interface = 1
    const val Partial = 2
    const val Mixin = 3
    const val Callback = 4
    const val Dictionary = 5
    const val Typedef = 6
    const val Includes = 7
    const val Namespace = 8
    const val Enum = 9
    const val Attribute = 10
    const val Const = 11
    const val Readonly = 12
    const val Static = 13
    const val Required = 14
    const val Optional = 15
    const val Stringifier = 16
    const val Getter = 17
    const val Setter = 18
    const val Deleter = 19
    const val Constructor = 20
    const val Inherit = 21
    const val Or = 22
    const val Maplike = 23
    const val Setlike = 24
    const val Sequence = 25
    const val AsyncSequence = 26
    const val Iterable = 27
    const val AsyncIterable = 28
    const val Any = 29
    const val Undefined = 30
    const val Void = 31
    const val Boolean = 32
    const val Byte = 33
    const val Octet = 34
    const val Bigint = 35
    const val Float = 36
    const val Double = 37
    const val Short = 38
    const val Long = 39
    const val Unrestricted = 40
    const val Unsigned = 41
    const val ByteString = 42
    const val DOMString = 43
    const val USVString = 44
    const val ArrayBuffer = 45
    const val SharedArrayBuffer = 46
    const val DataView = 47
    const val Int8Array = 48
    const val Int16Array = 49
    const val Int32Array = 50
    const val Uint8Array = 51
    const val Uint16Array = 52
    const val Uint32Array = 53
    const val Uint8ClampedArray = 54
    const val BigInt64Array = 55
    const val BigUint64Array = 56
    const val Float16Array = 57
    const val Float32Array = 58
    const val Float64Array = 59
    const val Promise = 60
    const val Record = 61
    const val LBrace = 62
    const val RBrace = 63
    const val LParen = 64
    const val RParen = 65
    const val LBracket = 66
    const val RBracket = 67
    const val Semicolon = 68
    const val LGeneric = 69
    const val RGeneric = 70
    const val Equal = 71
    const val Question = 72
    const val Colon = 73
    const val Comma = 74
    const val Variadic = 75
    const val Quote = 76
    const val Object = 77
    const val Symbol = 78
    const val FrozenArray = 79
    const val ObservableArray = 80
    const val Null = 81
    const val True = 82
    const val False = 83
    const val Infinity = 84
    const val NaN = 85
    const val Star = 86
    const val Minus = 87
    const val Dot = 88
    const val Integer = 89
    const val Decimal = 90
    const val Constant = 91
    const val Identifier = 92
    const val String = 93
    const val Whitespace = 94
    const val LineComment = 95
    const val BlockComment = 96
    const val ErrorChar = 97
    const val NegativeInfinity = 98
    val literals = mapOf(
        "interface" to Interface,
        "partial" to Partial,
        "mixin" to Mixin,
        "callback" to Callback,
        "dictionary" to Dictionary,
        "typedef" to Typedef,
        "includes" to Includes,
        "namespace" to Namespace,
        "enum" to Enum,
        "attribute" to Attribute,
        "const" to Const,
        "readonly" to Readonly,
        "static" to Static,
        "required" to Required,
        "optional" to Optional,
        "stringifier" to Stringifier,
        "getter" to Getter,
        "setter" to Setter,
        "deleter" to Deleter,
        "constructor" to Constructor,
        "inherit" to Inherit,
        "or" to Or,
        "maplike" to Maplike,
        "setlike" to Setlike,
        "sequence" to Sequence,
        "async_sequence" to AsyncSequence,
        "iterable" to Iterable,
        "async_iterable" to AsyncIterable,
        "any" to Any,
        "undefined" to Undefined,
        "void" to Void,
        "boolean" to Boolean,
        "byte" to Byte,
        "octet" to Octet,
        "bigint" to Bigint,
        "float" to Float,
        "double" to Double,
        "short" to Short,
        "long" to Long,
        "unrestricted" to Unrestricted,
        "unsigned" to Unsigned,
        "ByteString" to ByteString,
        "DOMString" to DOMString,
        "USVString" to USVString,
        "ArrayBuffer" to ArrayBuffer,
        "SharedArrayBuffer" to SharedArrayBuffer,
        "DataView" to DataView,
        "Int8Array" to Int8Array,
        "Int16Array" to Int16Array,
        "Int32Array" to Int32Array,
        "Uint8Array" to Uint8Array,
        "Uint16Array" to Uint16Array,
        "Uint32Array" to Uint32Array,
        "Uint8ClampedArray" to Uint8ClampedArray,
        "BigInt64Array" to BigInt64Array,
        "BigUint64Array" to BigUint64Array,
        "Float16Array" to Float16Array,
        "Float32Array" to Float32Array,
        "Float64Array" to Float64Array,
        "Promise" to Promise,
        "record" to Record,
        "{" to LBrace,
        "}" to RBrace,
        "(" to LParen,
        ")" to RParen,
        "[" to LBracket,
        "]" to RBracket,
        ";" to Semicolon,
        "<" to LGeneric,
        ">" to RGeneric,
        "=" to Equal,
        "?" to Question,
        ":" to Colon,
        "," to Comma,
        "..." to Variadic,
        "\"" to Quote,
        "object" to Object,
        "symbol" to Symbol,
        "FrozenArray" to FrozenArray,
        "ObservableArray" to ObservableArray,
        "null" to Null,
        "true" to True,
        "false" to False,
        "Infinity" to Infinity,
        "-Infinity" to NegativeInfinity,
        "NaN" to NaN,
        "*" to Star,
        "-" to Minus,
        "." to Dot,
    )
    val names = listOf(
        "unused",
        "Interface",
        "Partial",
        "Mixin",
        "Callback",
        "Dictionary",
        "Typedef",
        "Includes",
        "Namespace",
        "Enum",
        "Attribute",
        "Const",
        "Readonly",
        "Static",
        "Required",
        "Optional",
        "Stringifier",
        "Getter",
        "Setter",
        "Deleter",
        "Constructor",
        "Inherit",
        "Or",
        "Maplike",
        "Setlike",
        "Sequence",
        "AsyncSequence",
        "Iterable",
        "AsyncIterable",
        "Any",
        "Undefined",
        "Void",
        "Boolean",
        "Byte",
        "Octet",
        "Bigint",
        "Float",
        "Double",
        "Short",
        "Long",
        "Unrestricted",
        "Unsigned",
        "ByteString",
        "DOMString",
        "USVString",
        "ArrayBuffer",
        "SharedArrayBuffer",
        "DataView",
        "Int8Array",
        "Int16Array",
        "Int32Array",
        "Uint8Array",
        "Uint16Array",
        "Uint32Array",
        "Uint8ClampedArray",
        "BigInt64Array",
        "BigUint64Array",
        "Float16Array",
        "Float32Array",
        "Float64Array",
        "Promise",
        "Record",
        "LBrace",
        "RBrace",
        "LParen",
        "RParen",
        "LBracket",
        "RBracket",
        "Semicolon",
        "LGeneric",
        "RGeneric",
        "Equal",
        "Question",
        "Colon",
        "Comma",
        "Variadic",
        "Quote",
        "Object",
        "Symbol",
        "FrozenArray",
        "ObservableArray",
        "Null",
        "True",
        "False",
        "Infinity",
        "NaN",
        "Star",
        "Minus",
        "Dot",
        "Integer",
        "Decimal",
        "Constant",
        "Identifier",
        "String",
        "Whitespace",
        "LineComment",
        "BlockComment",
        "ErrorChar",
        "NegativeInfinity",
    )
}
