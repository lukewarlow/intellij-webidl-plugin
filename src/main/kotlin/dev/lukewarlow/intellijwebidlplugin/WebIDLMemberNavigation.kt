package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.TargetElementEvaluatorEx2
import com.intellij.codeInsight.navigation.MethodNavigationOffsetProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil

class WebIDLTargetElementEvaluator : TargetElementEvaluatorEx2() {
    // Keep named PSI for outlines and symbol search without turning member declarations
    // (or unresolved references) into Ctrl-click usage targets.
    override fun isAcceptableNamedParent(parent: PsiElement) =
        parent !is WebIDLPsiIdentifier || parent.role in WebIDLPsiIdentifier.DECLARATIONS
}

class WebIDLMemberNavigationOffsetProvider : MethodNavigationOffsetProvider, DumbAware {
    override fun getMethodNavigationOffsets(file: PsiFile, caretOffset: Int): IntArray? {
        if (file.language != WebIDLLanguage) return null
        return PsiTreeUtil.collectElements(file) {
            it.node.elementType == WebIDLStructure.DEFINITION || it.node.elementType == WebIDLStructure.MEMBER
        }.mapNotNull { element ->
            when (element.node.elementType) {
                WebIDLStructure.DEFINITION -> definitionName(element)?.textOffset
                else -> (memberName(element) ?: element).textOffset
            }
        }.distinct().sorted().toIntArray()
    }
}
