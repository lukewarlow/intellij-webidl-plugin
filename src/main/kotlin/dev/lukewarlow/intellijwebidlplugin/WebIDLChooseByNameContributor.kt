package dev.lukewarlow.intellijwebidlplugin

import com.intellij.navigation.ChooseByNameContributorEx
import com.intellij.navigation.NavigationItem
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.Processor
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.util.indexing.FindSymbolParameters
import com.intellij.util.indexing.IdFilter

abstract class WebIDLChooseByNameContributor(private val roles: Set<IdentifierRole>) : ChooseByNameContributorEx {
    override fun processNames(processor: Processor<in String>, scope: GlobalSearchScope, filter: IdFilter?) {
        val project = scope.project ?: return
        if (DumbService.isDumb(project)) return
        val keys = mutableListOf<String>()
        val index = FileBasedIndex.getInstance()
        index.processAllKeys(WebIDLDeclarationIndex.NAME, { key ->
            if (WebIDLDeclarationIndex.declarationRole(key) in roles) keys.add(key)
            true
        }, scope, filter)
        val seen = mutableSetOf<String>()
        // Do not load PSI (or nest index queries) while enumerating searchable names.
        for (key in keys) {
            ProgressManager.checkCanceled()
            val name = key.substringAfter(':')
            if (name !in seen && index.getContainingFiles(WebIDLDeclarationIndex.NAME, key, scope).isNotEmpty()) {
                seen.add(name)
                if (!processor.process(name)) return
            }
        }
    }

    override fun processElementsWithName(name: String, processor: Processor<in NavigationItem>, parameters: FindSymbolParameters) {
        val project = parameters.project
        if (DumbService.isDumb(project)) return
        val index = FileBasedIndex.getInstance()
        val files = roles.flatMap { role -> index.getContainingFiles(WebIDLDeclarationIndex.NAME, "${role.name}:$name", parameters.searchScope) }.toSet()
        for (file in files) {
            ProgressManager.checkCanceled()
            val id = (file as? com.intellij.openapi.vfs.VirtualFileWithId)?.id
            if (id != null && parameters.idFilter?.containsFileId(id) == false) continue
            val psi = PsiManager.getInstance(project).findFile(file) ?: continue
            for (identifier in PsiTreeUtil.findChildrenOfType(psi, WebIDLPsiIdentifier::class.java)) {
                if (identifier.text == name && identifier.role in roles && !processor.process(identifier)) return
            }
        }
    }
}

class WebIDLGoToClassContributor : WebIDLChooseByNameContributor(WEBIDL_CLASS_ROLES)
class WebIDLGoToSymbolContributor : WebIDLChooseByNameContributor(WEBIDL_SYMBOL_ROLES)
