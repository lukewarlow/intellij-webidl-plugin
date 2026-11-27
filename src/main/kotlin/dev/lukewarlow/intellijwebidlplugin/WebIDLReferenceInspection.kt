package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor

/** Generated and external definitions follow the same resolution rules as all other names. */
class WebIDLReferenceInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (DumbService.isDumb(holder.project)) return PsiElementVisitor.EMPTY_VISITOR
        val declarations = mutableMapOf<String, List<WebIDLPsiIdentifier>>()
        val globals = mutableMapOf<String, Boolean>()
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element is WebIDLForwardedMemberName) {
                    // A missing/invalid attribute type already has its own diagnostic; avoid cascading errors.
                    if (webIDLForwardingInterface(element) != null && element.reference.multiResolve(false).isEmpty())
                        holder.registerProblem(element, "Cannot resolve forwarded attribute '${element.text}'.", ProblemHighlightType.LIKE_UNKNOWN_SYMBOL)
                    return
                }
                if (element is WebIDLGlobalName && element.node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME) {
                    if (element.text != "*" && !globals.getOrPut(element.text) {
                            findGlobalInterfaces(holder.project, element.text, holder.file).isNotEmpty()
                        }) holder.registerProblem(element, "Cannot resolve global name '${element.text}'.", ProblemHighlightType.LIKE_UNKNOWN_SYMBOL)
                    return
                }
                val identifier = element as? WebIDLPsiIdentifier ?: return
                val reference = identifier.reference as? WebIDLReference ?: return
                val candidates = declarations.getOrPut(identifier.text) {
                    findWebIDLDeclarations(holder.project, identifier.text, localFile = holder.file)
                }
                if (candidates.any { it.role in reference.targetRoles }) return
                val subject = when (identifier.role) {
                    IdentifierRole.TYPE_REFERENCE -> "type"
                    IdentifierRole.INTERFACE_PARENT -> "parent interface"
                    IdentifierRole.DICTIONARY_PARENT -> "parent dictionary"
                    IdentifierRole.INCLUDES_INTERFACE -> "interface in includes statement"
                    IdentifierRole.INCLUDES_MIXIN -> "mixin in includes statement"
                    IdentifierRole.PARTIAL_INTERFACE -> "primary interface"
                    IdentifierRole.PARTIAL_DICTIONARY -> "primary dictionary"
                    IdentifierRole.PARTIAL_MIXIN -> "primary mixin"
                    IdentifierRole.PARTIAL_NAMESPACE -> "primary namespace"
                    else -> return
                }
                val message = if (candidates.isEmpty()) "Cannot resolve $subject '${identifier.text}'." else {
                    val found = candidates.map { it.role.name.lowercase().replace('_', ' ') }.distinct().joinToString(" or ")
                    "Invalid $subject '${identifier.text}': found $found."
                }
                val highlight = if (candidates.isEmpty()) ProblemHighlightType.LIKE_UNKNOWN_SYMBOL else ProblemHighlightType.GENERIC_ERROR
                holder.registerProblem(identifier, message, highlight)
            }
        }
    }
}
