package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.util.PsiTreeUtil

class WebIDLDuplicateDeclarationInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (DumbService.isDumb(holder.project)) return PsiElementVisitor.EMPTY_VISITOR
        val primaries = mutableMapOf<String, List<WebIDLPsiIdentifier>>()
        val members = mutableMapOf<Pair<String, IdentifierRole>, List<WebIDLPsiIdentifier>>()
        val memberGroups = mutableMapOf<Pair<String, IdentifierRole>, Map<String, List<WebIDLPsiIdentifier>>>()
        val parameters = mutableMapOf<WebIDLPsiIdentifier, List<List<String>>>()
        fun contributed(owner: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> = members.getOrPut(owner.text to webIDLPrimaryRole(owner.role)) {
            val result = webIDLContributedMembers(owner, holder.file).toMutableList()
            if (webIDLPrimaryRole(owner.role) == IdentifierRole.DICTIONARY) {
                val pending = ArrayDeque<WebIDLPsiIdentifier>()
                pending.add(owner)
                val visited = mutableSetOf<String>()
                while (pending.isNotEmpty()) {
                    ProgressManager.checkCanceled()
                    val current = pending.removeLast()
                    if (!visited.add(current.text)) continue
                    for (part in webIDLDefinitionParts(current, holder.file)) {
                        result.addAll(webIDLDeclaredMembers(part.parent))
                        part.parent.children.filterIsInstance<WebIDLPsiIdentifier>()
                            .filter { it.role == IdentifierRole.DICTIONARY_PARENT }
                            .flatMap { findWebIDLDeclarations(it.project, it.text, setOf(IdentifierRole.DICTIONARY), holder.file) }
                            .forEach(pending::add)
                    }
                }
            }
            result.distinct()
        }
        fun groups(owner: WebIDLPsiIdentifier) = memberGroups.getOrPut(owner.text to webIDLPrimaryRole(owner.role)) {
            contributed(owner).groupBy { it.text }
        }
        fun conflicts(first: WebIDLPsiIdentifier, second: WebIDLPsiIdentifier): Boolean {
            if (first == second || first.text != second.text) return false
            if (first.role != IdentifierRole.OPERATION || second.role != IdentifierRole.OPERATION) return true
            if (webIDLStaticMember(first) != webIDLStaticMember(second)) return false
            // Browser IDL can split overloads across partials. Only reject identical written
            // signatures here, rather than enforcing the spec's single-definition overload restriction.
            return parameters.getOrPut(first) { webIDLOperationParameterKey(first) } ==
                parameters.getOrPut(second) { webIDLOperationParameterKey(second) }
        }
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                val id = element as? WebIDLPsiIdentifier ?: return
                if (id.role in WebIDLPsiIdentifier.DECLARATIONS) {
                    if (webIDLIsForwardInterface(id)) return
                    val others = primaries.getOrPut(id.text) { findWebIDLDeclarations(holder.project, id.text, localFile = holder.file).filterNot(::webIDLIsForwardInterface) }
                    if (others.any { it != id }) holder.registerProblem(id, "Duplicate declaration '${id.text}'.", ProblemHighlightType.GENERIC_ERROR)
                    // Report collisions contributed entirely by mixins on the consuming interface.
                    if (id.role == IdentifierRole.INTERFACE) {
                        val own = webIDLDefinitionParts(id, holder.file).flatMap { webIDLDeclaredMembers(it.parent) }.toSet()
                        for ((name, group) in groups(id)) {
                            if (group.none { it in own } && group.any { a -> group.any { b -> conflicts(a, b) } })
                                holder.registerProblem(id, "Conflicting included member '$name'.", ProblemHighlightType.GENERIC_ERROR)
                        }
                    }
                    return
                }
                if (id.role == IdentifierRole.ARGUMENT) {
                    val same = id.parent.children.filterIsInstance<WebIDLPsiIdentifier>()
                        .count { it.role == IdentifierRole.ARGUMENT && it.text == id.text }
                    if (same > 1) holder.registerProblem(id, "Duplicate argument '${id.text}'.", ProblemHighlightType.GENERIC_ERROR)
                    return
                }
                if (id.role !in WebIDLPsiIdentifier.MEMBER_DECLARATIONS) return
                val definition = PsiTreeUtil.findFirstParent(id) { it.node.elementType == WebIDLStructure.DEFINITION } ?: return
                val owner = definitionName(definition) ?: return
                if (groups(owner)[id.text].orEmpty().any { conflicts(id, it) })
                    holder.registerProblem(id, "Duplicate member '${id.text}' in '${owner.text}'.", ProblemHighlightType.GENERIC_ERROR)
            }
        }
    }
}
