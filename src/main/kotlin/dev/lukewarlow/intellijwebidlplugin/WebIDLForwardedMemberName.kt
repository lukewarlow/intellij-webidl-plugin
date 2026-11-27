package dev.lukewarlow.intellijwebidlplugin

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementResolveResult
import com.intellij.psi.PsiPolyVariantReferenceBase
import com.intellij.psi.ResolveResult

class WebIDLForwardedMemberName(node: ASTNode) : ASTWrapperPsiElement(node) {
    override fun getReference(): WebIDLForwardedMemberReference = WebIDLForwardedMemberReference(this)
}

class WebIDLForwardedMemberReference(element: WebIDLForwardedMemberName) :
    PsiPolyVariantReferenceBase<WebIDLForwardedMemberName>(element, TextRange(0, element.textLength)) {
    override fun multiResolve(incompleteCode: Boolean): Array<ResolveResult> = webIDLForwardingAttributes(element)
        .filter { it.text == element.text }.map { PsiElementResolveResult(it) }.toTypedArray()
    override fun getVariants(): Array<Any> = emptyArray() // The completion contributor supplies labelled entries.
    override fun handleElementRename(newElementName: String): PsiElement {
        val file = com.intellij.psi.PsiFileFactory.getInstance(element.project).createFileFromText("forward.webidl", WebIDLFileType.INSTANCE,
            "interface Example { [PutForwards=$newElementName] readonly attribute Target value; };")
        val replacement = com.intellij.psi.util.PsiTreeUtil.findChildOfType(file, WebIDLForwardedMemberName::class.java)
            ?: throw com.intellij.util.IncorrectOperationException("Invalid member name: $newElementName")
        if (replacement.text != newElementName) throw com.intellij.util.IncorrectOperationException("Invalid member name: $newElementName")
        element.firstChild.replace(replacement.firstChild)
        return element
    }
}

/** Resolve a plain interface type through typedefs, without mistaking a generic's element type for its own type. */
internal fun webIDLForwardingInterface(element: WebIDLForwardedMemberName): WebIDLPsiIdentifier? {
    val member = memberName(element.parent)?.takeIf { it.role == IdentifierRole.ATTRIBUTE } ?: return null
    val tokens = webIDLTokens(member.parent.text)
    val attributeIndex = tokens.indexOfFirst { it.text == "attribute" }
    val type = tokens.getOrNull(attributeIndex + 1)?.text ?: return null
    if (attributeIndex < 0 || tokens.getOrNull(attributeIndex + 2)?.text != member.text) return null
    var name = type
    val visited = mutableSetOf<String>()
    while (visited.add(name)) {
        ProgressManager.checkCanceled()
        val declaration = findWebIDLDeclarations(element.project, name, setOf(IdentifierRole.INTERFACE, IdentifierRole.TYPEDEF), element.containingFile)
            .firstOrNull() ?: return null
        if (declaration.role == IdentifierRole.INTERFACE) return declaration
        val alias = webIDLTokens(declaration.parent.text).dropWhile { it.text != "typedef" }.drop(1)
        if (alias.size != 3 || alias[1].text != declaration.text || alias[2].text != ";") return null
        name = alias[0].text
    }
    return null
}

internal fun webIDLForwardingAttributes(element: WebIDLForwardedMemberName): List<WebIDLPsiIdentifier> {
    val target = webIDLForwardingInterface(element) ?: return emptyList()
    val pending = ArrayDeque<WebIDLPsiIdentifier>()
    pending.add(target)
    val visited = mutableSetOf<String>()
    val attributes = linkedMapOf<String, List<WebIDLPsiIdentifier>>()
    while (pending.isNotEmpty()) {
        ProgressManager.checkCanceled()
        val current = pending.removeFirst()
        if (!visited.add(current.text)) continue
        webIDLContributedMembers(current, element.containingFile).filter { it.role == IdentifierRole.ATTRIBUTE && !webIDLStaticMember(it) }
            .groupBy { it.text }.forEach { (name, group) -> attributes.putIfAbsent(name, group) }
        current.parent.children.filterIsInstance<WebIDLPsiIdentifier>().filter { it.role == IdentifierRole.INTERFACE_PARENT }
            .flatMap { findWebIDLDeclarations(element.project, it.text, setOf(IdentifierRole.INTERFACE), element.containingFile) }
            .forEach(pending::add)
    }
    return attributes.values.flatten()
}
