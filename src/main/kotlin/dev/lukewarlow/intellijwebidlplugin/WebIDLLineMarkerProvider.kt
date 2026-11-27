package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.codeInsight.navigation.NavigationGutterIconBuilder
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement

class WebIDLLineMarkerProvider : RelatedItemLineMarkerProvider() {
    override fun getName() = "WebIDL inheritance"

    override fun collectNavigationMarkers(element: PsiElement, result: MutableCollection<in RelatedItemLineMarkerInfo<*>>) {
        // Line markers belong to leaves, otherwise scrolling can make the icons flicker.
        if (element.firstChild != null || DumbService.isDumb(element.project)) return
        val identifier = element.parent as? WebIDLPsiIdentifier ?: return
        val parentRole = when (identifier.role) {
            IdentifierRole.INTERFACE -> IdentifierRole.INTERFACE_PARENT
            IdentifierRole.DICTIONARY -> IdentifierRole.DICTIONARY_PARENT
            else -> null
        }
        val targets = when (identifier.role) {
            IdentifierRole.INTERFACE_PARENT, IdentifierRole.DICTIONARY_PARENT -> listOfNotNull(identifier.reference?.resolve())
            else -> if (parentRole == null) return else findIdentifiers(element.project, identifier.text)
                .filter { it.role == parentRole && it.text == identifier.text }
                .mapNotNull { reference -> reference.parent.children.filterIsInstance<WebIDLPsiIdentifier>()
                    .firstOrNull { it.role == identifier.role } }
        }
        if (targets.isEmpty()) return
        result.add(NavigationGutterIconBuilder.create(if (parentRole == null) AllIcons.Gutter.ImplementingMethod else AllIcons.Gutter.ImplementedMethod)
            .setTooltipText(if (parentRole == null) "Go to parent declaration" else "Go to derived declarations")
            .setTargets(targets).createLineMarkerInfo(element))
    }
}
