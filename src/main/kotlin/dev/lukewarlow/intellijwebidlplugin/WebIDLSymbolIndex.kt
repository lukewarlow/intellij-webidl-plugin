package dev.lukewarlow.intellijwebidlplugin

import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiManager
import com.intellij.psi.PsiFile
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.util.indexing.*
import com.intellij.util.io.EnumeratorStringDescriptor

/** Candidate files for declarations and inheritance, built from file content without loading PSI. */
class WebIDLSymbolIndex : ScalarIndexExtension<String>() {
    override fun getName() = NAME
    override fun getVersion() = 4
    override fun dependsOnFileContent() = true
    override fun getKeyDescriptor() = EnumeratorStringDescriptor.INSTANCE
    override fun getInputFilter() = DefaultFileTypeSpecificInputFilter(WebIDLFileType.INSTANCE)
    override fun getIndexer() = DataIndexer<String, Void, FileContent> { input -> indexText(input.contentAsText) }

    companion object {
        val NAME: ID<String, Void> = ID.create("dev.lukewarlow.webidl.symbols")
        fun indexText(text: CharSequence): Map<String, Void?> {
            val result = mutableMapOf<String, Void?>()
            val lexer = WebIDLLexerProvider()
            lexer.start(text)
            while (lexer.tokenType != null) {
                if (WebIDLParserDefinition.IDENTIFIERS.contains(lexer.tokenType))
                    result[text.subSequence(lexer.tokenStart, lexer.tokenEnd).toString()] = null
                lexer.advance()
            }
            return result
        }
    }
}

fun findIdentifiers(project: Project, name: String): List<WebIDLPsiIdentifier> {
    if (DumbService.isDumb(project)) return emptyList()
    // Finish the index query before opening PSI: nested index access can deadlock.
    val files = FileBasedIndex.getInstance().getContainingFiles(WebIDLSymbolIndex.NAME, name, GlobalSearchScope.allScope(project))
    return files.flatMap { file ->
        ProgressManager.checkCanceled()
        val psi = PsiManager.getInstance(project).findFile(file)
        if (psi == null) emptyList() else {
            val identifiers = CachedValuesManager.getCachedValue(psi) {
                CachedValueProvider.Result.create(
                    PsiTreeUtil.findChildrenOfType(psi, WebIDLPsiIdentifier::class.java).groupBy { it.text }, psi
                )
            }
            identifiers[name].orEmpty()
        }
    }
}

/** Global aliases can name several interfaces, independently of their declaration names. */
fun findGlobalInterfaces(project: Project, name: String, localFile: PsiFile? = null): List<WebIDLPsiIdentifier> {
    val files = if (DumbService.isDumb(project)) emptyList() else FileBasedIndex.getInstance().getContainingFiles(
        WebIDLDeclarationIndex.NAME, WebIDLDeclarationIndex.globalKey(name), GlobalSearchScope.allScope(project)
    )
    val psiFiles = linkedSetOf<PsiFile>()
    localFile?.let(psiFiles::add)
    for (file in files) PsiManager.getInstance(project).findFile(file)?.let(psiFiles::add)
    return psiFiles.flatMap { psi ->
        ProgressManager.checkCanceled()
        val globals = CachedValuesManager.getCachedValue(psi) {
            val declarations = PsiTreeUtil.findChildrenOfType(psi, WebIDLGlobalName::class.java)
                .filter { it.node.elementType == WebIDLStructure.GLOBAL_NAME && it.parent.node.elementType == WebIDLStructure.DEFINITION }
                .mapNotNull { global ->
                    global.parent.children.filterIsInstance<WebIDLPsiIdentifier>()
                        .firstOrNull { it.role == IdentifierRole.INTERFACE }?.let { global.text to it }
                }
            CachedValueProvider.Result.create(declarations, psi)
        }
        globals.filter { name == "*" || it.first == name }.map { it.second }
    }.distinct()
}

/** Resolve declarations by kind, rather than opening every file containing a reference to the name. */
fun findWebIDLDeclarations(project: Project, name: String, roles: Set<IdentifierRole> = WebIDLPsiIdentifier.DECLARATIONS,
                          localFile: PsiFile? = null): List<WebIDLPsiIdentifier> = findWebIDLNamedSymbols(project, name, roles, localFile)

internal fun findWebIDLNamedSymbols(project: Project, name: String, roles: Set<IdentifierRole>,
                                   localFile: PsiFile? = null): List<WebIDLPsiIdentifier> {
    val psiFiles = linkedSetOf<PsiFile>()
    localFile?.let(psiFiles::add)
    if (!DumbService.isDumb(project)) {
        val index = FileBasedIndex.getInstance()
        val scope = GlobalSearchScope.allScope(project)
        val files = roles.flatMap { index.getContainingFiles(WebIDLDeclarationIndex.NAME, "${it.name}:$name", scope) }.toSet()
        // Index queries finish before candidate PSI is loaded.
        for (file in files) PsiManager.getInstance(project).findFile(file)?.let(psiFiles::add)
    }
    return psiFiles.flatMap { psi ->
        ProgressManager.checkCanceled()
        val declarations = CachedValuesManager.getCachedValue(psi) {
            CachedValueProvider.Result.create(PsiTreeUtil.findChildrenOfType(psi, WebIDLPsiIdentifier::class.java)
                .filter { it.role in WEBIDL_SYMBOL_ROLES || it.role == IdentifierRole.INCLUDES_INTERFACE }.groupBy { it.text }, psi)
        }
        declarations[name].orEmpty().filter { it.role in roles }
    }.sortedBy(::webIDLIsForwardInterface)
}
