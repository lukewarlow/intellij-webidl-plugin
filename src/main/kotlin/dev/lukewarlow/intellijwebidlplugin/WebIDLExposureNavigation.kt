package dev.lukewarlow.intellijwebidlplugin

import com.intellij.icons.AllIcons
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.FileBasedIndex

internal fun webIDLExposureNames(declaration: WebIDLPsiIdentifier): List<String> {
    val direct = declaration.parent.children.filterIsInstance<WebIDLGlobalName>()
        .filter { it.node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME }.map { it.text }
    if (direct.isNotEmpty()) return direct
    if (declaration.role in WEBIDL_PARTIAL_ROLES) {
        return findWebIDLDeclarations(declaration.project, declaration.text, setOf(webIDLPrimaryRole(declaration.role)), declaration.containingFile)
            .flatMap { webIDLExposureNames(it) }.distinct()
    }
    if (declaration.role !in WebIDLPsiIdentifier.MEMBER_DECLARATIONS) return emptyList()
    // Members without their own exposure annotation use the containing definition's annotation.
    val owner = PsiTreeUtil.findFirstParent(declaration) { it.node.elementType == WebIDLStructure.DEFINITION }
        ?.let(::definitionName) ?: return emptyList()
    return webIDLExposureNames(owner)
}

internal fun webIDLExposureGlobals(declaration: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> =
    webIDLExposureNames(declaration).flatMap { findGlobalInterfaces(declaration.project, it, declaration.containingFile) }.distinct()

internal fun webIDLExposedDeclarations(global: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> {
    if (global.role != IdentifierRole.INTERFACE) return emptyList()
    val aliases = global.parent.children.filterIsInstance<WebIDLGlobalName>()
        .filter { it.node.elementType == WebIDLStructure.GLOBAL_NAME }.map { it.text }
    return webIDLExposedDeclarations(aliases, global.containingFile)
}

/** Shared by the combined global-interface gutter and navigation from an individual alias. */
internal fun webIDLExposedDeclarations(aliases: Collection<String>, localFile: PsiFile): List<WebIDLPsiIdentifier> {
    if (aliases.isEmpty()) return emptyList()
    val project = localFile.project
    val files = linkedSetOf<PsiFile>(localFile)
    if (!DumbService.isDumb(project)) {
        val index = FileBasedIndex.getInstance()
        val scope = GlobalSearchScope.allScope(project)
        val candidates = (aliases + "*").flatMap { index.getContainingFiles(WebIDLDeclarationIndex.NAME, WebIDLDeclarationIndex.exposureKey(it), scope) }.toSet()
        for (file in candidates) PsiManager.getInstance(project).findFile(file)?.let(files::add)
    }
    return files.flatMap { file ->
        ProgressManager.checkCanceled()
        PsiTreeUtil.findChildrenOfType(file, WebIDLGlobalName::class.java)
            .filter { it.node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME && (it.text == "*" || it.text in aliases) }
            .mapNotNull { name -> definitionName(name.parent) ?: memberName(name.parent) }
    }.distinct()
}

class WebIDLExposureGlobalsLineMarkerProvider : WebIDLRelatedDeclarationLineMarkerProvider(
    "exposure globals", "Go to globals exposing this declaration", AllIcons.Nodes.Package,
) {
    override fun tooltipText(identifier: WebIDLPsiIdentifier, targets: List<WebIDLPsiIdentifier>): String =
        "Go to globals exposing '${identifier.name}': ${exposureTargetNames(targets)}"

    override fun targets(identifier: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> =
        if (identifier.role in WEBIDL_SYMBOL_ROLES && (identifier.role in WebIDLPsiIdentifier.DECLARATIONS ||
                identifier.parent.children.filterIsInstance<WebIDLGlobalName>().any { it.node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME }))
            webIDLExposureGlobals(identifier) else emptyList()
}

class WebIDLExposedDeclarationsLineMarkerProvider : WebIDLRelatedDeclarationLineMarkerProvider(
    "exposed declarations", "Go to declarations exposed on this global", AllIcons.Actions.ShowAsTree,
) {
    override fun tooltipText(identifier: WebIDLPsiIdentifier, targets: List<WebIDLPsiIdentifier>): String =
        "Go to declarations exposed on '${identifier.name}': ${exposureTargetNames(targets)}"

    override fun targets(identifier: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> = webIDLExposedDeclarations(identifier)
}

private fun exposureTargetNames(targets: List<WebIDLPsiIdentifier>): String =
    targets.map { it.name }.distinct().sorted().joinToString(limit = 5, truncated = "…")
