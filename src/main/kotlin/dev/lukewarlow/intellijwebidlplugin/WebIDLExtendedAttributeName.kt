package dev.lukewarlow.intellijwebidlplugin

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import com.intellij.openapi.paths.WebReference
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiReference

/** Only names in attribute position link to the spec; payloads and ordinary identifiers do not. */
class WebIDLExtendedAttributeName(node: ASTNode) : ASTWrapperPsiElement(node) {
    val specUrl: String?
        get() = WebIDLExtendedAttributes.definitions[text]?.specUrl

    override fun getReference(): PsiReference? = specUrl?.let {
        WebReference(this, TextRange(0, textLength), it)
    }

    companion object {
        val knownNames: Set<String> get() = WebIDLExtendedAttributes.definitions.keys
    }
}
