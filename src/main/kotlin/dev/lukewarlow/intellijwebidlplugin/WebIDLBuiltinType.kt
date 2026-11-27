package dev.lukewarlow.intellijwebidlplugin

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import com.intellij.openapi.paths.WebReference
import com.intellij.psi.PsiReference
import com.intellij.psi.TokenType

/** Only parsed type names link to documentation; argument names and attribute payloads do not. */
class WebIDLBuiltinType(node: ASTNode) : ASTWrapperPsiElement(node) {
    val specUrl: String?
        get() = WebIDLBuiltinTypes.specUrls[webIDLTokens(text).joinToString(" ") { it.text }]

    override fun getReference(): PsiReference? = references.firstOrNull()

    override fun getReferences(): Array<PsiReference> {
        val url = specUrl ?: return PsiReference.EMPTY_ARRAY
        // Each word of a compound type has the same target, leaving comments and whitespace alone.
        return node.getChildren(null).filter {
            it.elementType != TokenType.WHITE_SPACE && !WebIDLParserDefinition.COMMENTS.contains(it.elementType)
        }.map { WebReference(this, it.textRange.shiftLeft(textOffset), url) }.toTypedArray<PsiReference>()
    }
}

internal object WebIDLBuiltinTypes {
    private val anchors = listOf(
        "any", "undefined", "void", "boolean", "byte", "octet", "bigint", "float", "double", "short", "long",
        "DOMString", "ByteString", "USVString", "object", "symbol", "ArrayBuffer", "SharedArrayBuffer", "DataView",
        "Int8Array", "Int16Array", "Int32Array", "Uint8Array", "Uint16Array", "Uint32Array", "Uint8ClampedArray",
        "BigInt64Array", "BigUint64Array", "Float16Array", "Float32Array", "Float64Array",
        "sequence", "record", "iterable", "maplike", "setlike",
    ).associateWith { "idl-$it" } + mapOf(
        "unsigned short" to "idl-unsigned-short",
        "unsigned long" to "idl-unsigned-long",
        "long long" to "idl-long-long",
        "unsigned long long" to "idl-unsigned-long-long",
        "unrestricted float" to "idl-unrestricted-float",
        "unrestricted double" to "idl-unrestricted-double",
        "Promise" to "idl-promise",
        "FrozenArray" to "idl-frozen-array",
        "ObservableArray" to "idl-observable-array",
        // The standard retains this anchor after renaming the type to async_sequence.
        "async_sequence" to "idl-async-iterable-type",
        "async_iterable" to "idl-async-iterable-declaration",
    )

    val specUrls: Map<String, String> = anchors.mapValues { "https://webidl.spec.whatwg.org/#${it.value}" }
}
