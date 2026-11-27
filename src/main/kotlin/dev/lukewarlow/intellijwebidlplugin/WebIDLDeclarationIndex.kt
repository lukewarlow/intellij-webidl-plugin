package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lang.LighterASTNode
import com.intellij.lang.PsiBuilderFactory
import com.intellij.openapi.util.Ref
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.*
import com.intellij.util.io.EnumeratorStringDescriptor

/** Completion reads declaration names without loading the PSI of every matching file. */
class WebIDLDeclarationIndex : ScalarIndexExtension<String>() {
    override fun getName() = NAME
    override fun getVersion() = 9
    override fun dependsOnFileContent() = true
    override fun getKeyDescriptor() = EnumeratorStringDescriptor.INSTANCE
    override fun getInputFilter() = DefaultFileTypeSpecificInputFilter(WebIDLFileType.INSTANCE)
    override fun getIndexer() = DataIndexer<String, Void, FileContent> { indexText(it.contentAsText) }

    companion object {
        val NAME: ID<String, Void> = ID.create("dev.lukewarlow.webidl.declarations")
        fun globalKey(name: String) = "@global:$name"
        fun exposureKey(name: String) = "@exposed:$name"
        fun declarationRole(key: String): IdentifierRole? =
            if (key.startsWith('@')) null else IdentifierRole.valueOf(key.substringBefore(':'))

        fun indexText(text: CharSequence): Map<String, Void?> {
            val result = mutableMapOf<String, Void?>()
            val builder = PsiBuilderFactory.getInstance().createBuilder(WebIDLParserDefinition(), WebIDLLexerProvider(), text)
            WebIDLPsiParser().buildTree(WebIDLParserDefinition.FILE, builder)
            val tree = builder.lightTree
            fun visit(node: LighterASTNode, globalOwner: Boolean = false) {
                ProgressManager.checkCanceled()
                if (node.tokenType == WebIDLStructure.GLOBAL_NAME && globalOwner) {
                    result[globalKey(text.subSequence(node.startOffset, node.endOffset).toString())] = null
                    result[globalKey("*")] = null
                    return
                }
                if (node.tokenType == WebIDLStructure.EXPOSED_GLOBAL_NAME) {
                    result[exposureKey(text.subSequence(node.startOffset, node.endOffset).toString())] = null
                    return
                }
                val role = (node.tokenType as? WebIDLIdentifierElementType)?.role
                if (role != null) {
                    if (role in WEBIDL_SYMBOL_ROLES || role == IdentifierRole.INCLUDES_INTERFACE)
                        result["${role.name}:${text.subSequence(node.startOffset, node.endOffset)}"] = null
                    return
                }
                val reference = Ref<Array<LighterASTNode>>()
                val count = tree.getChildren(node, reference)
                val children = reference.get() ?: return
                try {
                    val primaryInterface = node.tokenType == WebIDLStructure.DEFINITION &&
                        (0 until count).any { children[it].tokenType == IdentifierRole.INTERFACE.elementType }
                    for (index in 0 until count) visit(children[index], primaryInterface)
                }
                finally { tree.disposeChildren(children, count) }
            }
            visit(tree.root)
            return result
        }
    }
}

data class WebIDLCompletionDeclaration(val name: String, val role: IdentifierRole)

fun completionDeclarations(project: Project, file: PsiFile, prefixMatches: (String) -> Boolean,
                           roles: Set<IdentifierRole>): Set<WebIDLCompletionDeclaration> {
    val result = linkedSetOf<WebIDLCompletionDeclaration>()
    if (!DumbService.isDumb(project)) {
        val index = FileBasedIndex.getInstance()
        val scope = GlobalSearchScope.allScope(project)
        val candidates = mutableListOf<WebIDLCompletionDeclaration>()
        index.processAllKeys(WebIDLDeclarationIndex.NAME, { key ->
            ProgressManager.checkCanceled()
            val role = WebIDLDeclarationIndex.declarationRole(key)
            val name = key.substringAfter(':')
            if (role != null && role in roles && prefixMatches(name)) candidates.add(WebIDLCompletionDeclaration(name, role))
            true
        }, scope, null)
        // Finish key iteration before querying files (no nested index access).
        for (candidate in candidates) {
            ProgressManager.checkCanceled()
            if (index.getContainingFiles(WebIDLDeclarationIndex.NAME, "${candidate.role.name}:${candidate.name}", scope).isNotEmpty())
                result.add(candidate)
        }
    }
    // Include the current file even when it is new, unsaved, or not in project content.
    for (identifier in PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)) {
        if (identifier.role in roles && prefixMatches(identifier.text))
            result.add(WebIDLCompletionDeclaration(identifier.text, identifier.role))
    }
    return result
}
