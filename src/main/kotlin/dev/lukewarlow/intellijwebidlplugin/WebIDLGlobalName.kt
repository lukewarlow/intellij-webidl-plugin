package dev.lukewarlow.intellijwebidlplugin

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementResolveResult
import com.intellij.psi.PsiPolyVariantReferenceBase
import com.intellij.psi.PsiReference
import com.intellij.psi.ResolveResult

class WebIDLGlobalName(node: ASTNode) : ASTWrapperPsiElement(node) {
    override fun getReference(): PsiReference? = when {
        node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME -> WebIDLGlobalReference(this)
        node.elementType == WebIDLStructure.GLOBAL_NAME && definitionName(parent)?.role == IdentifierRole.INTERFACE -> WebIDLExposureReference(this)
        else -> null
    }
}

class WebIDLExposureReference(element: WebIDLGlobalName) :
    PsiPolyVariantReferenceBase<WebIDLGlobalName>(element, TextRange(0, element.textLength), true) {
    override fun multiResolve(incompleteCode: Boolean): Array<ResolveResult> {
        val owner = definitionName(element.parent)
        return webIDLExposedDeclarations(listOf(element.text), element.containingFile).filter { it != owner }
            .map { PsiElementResolveResult(it) }.toTypedArray()
    }

    // This is reverse navigation, not a spelling dependency on any exposed declaration.
    override fun handleElementRename(newElementName: String): PsiElement = element
    override fun getVariants(): Array<Any> = emptyArray()
}

class WebIDLGlobalReference(element: WebIDLGlobalName) :
    PsiPolyVariantReferenceBase<WebIDLGlobalName>(element, TextRange(0, element.textLength)) {
    override fun multiResolve(incompleteCode: Boolean): Array<ResolveResult> =
        findGlobalInterfaces(element.project, element.text, element.containingFile).map { PsiElementResolveResult(it) }.toTypedArray()

    // Global names are aliases: renaming the interface must preserve its exposure names.
    override fun handleElementRename(newElementName: String): PsiElement = element
    override fun getVariants(): Array<Any> = emptyArray()
}
