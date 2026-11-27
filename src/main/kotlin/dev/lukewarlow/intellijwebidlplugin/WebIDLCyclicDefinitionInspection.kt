package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor

class WebIDLCyclicDefinitionInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (DumbService.isDumb(holder.project)) return PsiElementVisitor.EMPTY_VISITOR
        val declarations = mutableMapOf<String, List<WebIDLPsiIdentifier>>()
        val adjacency = mutableMapOf<WebIDLPsiIdentifier, List<WebIDLPsiIdentifier>>()

        fun resolve(identifier: WebIDLPsiIdentifier): WebIDLPsiIdentifier? {
            val reference = identifier.reference as? WebIDLReference ?: return null
            return declarations.getOrPut(identifier.text) {
                findWebIDLDeclarations(holder.project, identifier.text, localFile = holder.file)
            }.firstOrNull { it.role in reference.targetRoles }
        }
        fun edgeRole(role: IdentifierRole): IdentifierRole? = when (role) {
            IdentifierRole.INTERFACE -> IdentifierRole.INTERFACE_PARENT
            IdentifierRole.DICTIONARY -> IdentifierRole.DICTIONARY_PARENT
            IdentifierRole.TYPEDEF -> IdentifierRole.TYPE_REFERENCE
            else -> null
        }
        fun dependencies(declaration: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> = adjacency.getOrPut(declaration) {
            declaration.parent.children.filterIsInstance<WebIDLPsiIdentifier>()
                .filter { it.role == edgeRole(declaration.role) }.mapNotNull(::resolve)
                .filter { it.role == declaration.role }
        }

        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                val reference = element as? WebIDLPsiIdentifier ?: return
                if (reference.role !in setOf(IdentifierRole.INTERFACE_PARENT, IdentifierRole.DICTIONARY_PARENT, IdentifierRole.TYPE_REFERENCE)) return
                val origin = definitionName(reference.parent) ?: return
                if (reference.role != edgeRole(origin.role)) return
                val target = resolve(reference) ?: return
                if (target.role != origin.role) return
                val visited = mutableSetOf<WebIDLPsiIdentifier>()
                val pending = ArrayDeque<WebIDLPsiIdentifier>()
                pending.add(target)
                while (pending.isNotEmpty()) {
                    ProgressManager.checkCanceled()
                    val current = pending.removeLast()
                    if (current == origin) {
                        val kind = if (origin.role == IdentifierRole.TYPEDEF) "typedef definition" else
                            "${origin.role.name.lowercase()} inheritance"
                        holder.registerProblem(reference, "Cyclic $kind involving '${origin.text}'.", ProblemHighlightType.GENERIC_ERROR)
                        return
                    }
                    if (visited.add(current)) pending.addAll(dependencies(current))
                }
            }
        }
    }
}
