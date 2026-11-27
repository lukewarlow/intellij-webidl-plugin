package dev.lukewarlow.intellijwebidlplugin

import com.intellij.ide.structureView.*
import com.intellij.ide.util.treeView.smartTree.Sorter
import com.intellij.lang.PsiStructureViewFactory
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAware
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

class WebIDLStructureViewFactory : PsiStructureViewFactory, DumbAware {
    override fun getStructureViewBuilder(file: PsiFile) = object : TreeBasedStructureViewBuilder() {
        override fun createStructureViewModel(editor: Editor?) = object : StructureViewModelBase(file, editor, WebIDLStructureElement(file)) {
            override fun findAcceptableElement(element: PsiElement): Any? {
                var current: PsiElement? = element
                while (current != null) {
                    if (current is WebIDLPsiIdentifier && (current.role in WEBIDL_SYMBOL_ROLES || current.role == IdentifierRole.ARGUMENT)) return current
                    if (current.node.elementType == WebIDLStructure.MEMBER) return memberName(current) ?: current
                    if (current.node.elementType == WebIDLStructure.DEFINITION) return definitionName(current)
                    if (current is PsiFile) return current
                    current = current.parent
                }
                return null
            }
        }.withSorters(Sorter.ALPHA_SORTER)
    }
}

class WebIDLStructureElement(private val element: PsiElement) : StructureViewTreeElement {
    override fun getValue() = element
    override fun getPresentation() = webIDLPresentation(element)
    override fun navigate(requestFocus: Boolean) { (element as? Navigatable)?.navigate(requestFocus) }
    override fun canNavigate() = (element as? Navigatable)?.canNavigate() == true
    override fun canNavigateToSource() = (element as? Navigatable)?.canNavigateToSource() == true
    override fun getChildren(): Array<StructureViewTreeElement> {
        if (!element.isValid) return emptyArray()
        if (element is PsiFile) return element.children
            .filter { it.node.elementType == WebIDLStructure.DEFINITION }
            .mapNotNull(::definitionName).map(::WebIDLStructureElement).toTypedArray()
        val identifier = element as? WebIDLPsiIdentifier
        if (identifier?.role == IdentifierRole.ARGUMENT) return emptyArray()
        if (identifier != null && (identifier.role in WebIDLPsiIdentifier.DECLARATIONS || identifier.role in WEBIDL_PARTIAL_ROLES)) {
            val definition = identifier.parent
            val body = definition.children.firstOrNull { it.node.elementType == WebIDLStructure.BODY }
            if (body != null) return body.children.filter { it.node.elementType == WebIDLStructure.MEMBER }
                .map { WebIDLStructureElement(memberName(it) ?: it) }.toTypedArray()
        }
        val owner = identifier?.parent ?: element
        return owner.children.filterIsInstance<WebIDLPsiIdentifier>().filter { it.role == IdentifierRole.ARGUMENT }
            .map(::WebIDLStructureElement).toTypedArray()
    }
}
