package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.codeInsight.navigation.NavigationGutterIconBuilder
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import javax.swing.Icon

/** Separate providers give each relationship its own Gutter Icons settings entry. */
abstract class WebIDLRelatedDeclarationLineMarkerProvider(
    private val title: String,
    private val tooltip: String,
    private val markerIcon: Icon,
) : RelatedItemLineMarkerProvider() {
    override fun getName() = "WebIDL $title"
    override fun getIcon() = markerIcon

    protected abstract fun targets(identifier: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier>
    protected open fun tooltipText(identifier: WebIDLPsiIdentifier, targets: List<WebIDLPsiIdentifier>): String = tooltip

    override fun collectNavigationMarkers(element: PsiElement, result: MutableCollection<in RelatedItemLineMarkerInfo<*>>) {
        // Anchor markers to the name's leaf, so they remain stable while scrolling.
        if (element.firstChild != null || DumbService.isDumb(element.project)) return
        val identifier = element.parent as? WebIDLPsiIdentifier ?: return
        val targets = targets(identifier).filter { it != identifier }.distinct()
        if (targets.isEmpty()) return
        result.add(NavigationGutterIconBuilder.create(markerIcon)
            .setTooltipText(tooltipText(identifier, targets))
            .setPopupTitle(tooltip)
            .setTargets(targets)
            .createLineMarkerInfo(element))
    }
}

private val partialRoles = mapOf(
    IdentifierRole.INTERFACE to IdentifierRole.PARTIAL_INTERFACE,
    IdentifierRole.DICTIONARY to IdentifierRole.PARTIAL_DICTIONARY,
    IdentifierRole.MIXIN to IdentifierRole.PARTIAL_MIXIN,
    IdentifierRole.NAMESPACE to IdentifierRole.PARTIAL_NAMESPACE,
)

class WebIDLPartialDefinitionsLineMarkerProvider : WebIDLRelatedDeclarationLineMarkerProvider(
    "partial definitions", "Go to partial definitions", AllIcons.Actions.ListFiles,
) {
    override fun targets(identifier: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> {
        val role = partialRoles[identifier.role] ?: return emptyList()
        return findIdentifiers(identifier.project, identifier.text).filter { it.role == role }
    }
}

class WebIDLPrimaryDefinitionLineMarkerProvider : WebIDLRelatedDeclarationLineMarkerProvider(
    "primary definitions", "Go to primary definition", AllIcons.General.ArrowUp,
) {
    override fun targets(identifier: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> {
        val role = partialRoles.entries.firstOrNull { it.value == identifier.role }?.key ?: return emptyList()
        return findIdentifiers(identifier.project, identifier.text).filter { it.role == role }
    }
}

class WebIDLIncludedMixinsLineMarkerProvider : WebIDLRelatedDeclarationLineMarkerProvider(
    "included mixins", "Go to included mixins", AllIcons.Nodes.Include,
) {
    override fun targets(identifier: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> {
        if (identifier.role != IdentifierRole.INTERFACE) return emptyList()
        val mixinNames = findIdentifiers(identifier.project, identifier.text)
            .filter { it.role == IdentifierRole.INCLUDES_INTERFACE }
            .flatMap { it.parent.children.filterIsInstance<WebIDLPsiIdentifier>() }
            .filter { it.role == IdentifierRole.INCLUDES_MIXIN }.map { it.text }.distinct()
        return mixinNames.flatMap { name ->
            findIdentifiers(identifier.project, name).filter { it.role == IdentifierRole.MIXIN }
        }
    }
}

class WebIDLMixinConsumersLineMarkerProvider : WebIDLRelatedDeclarationLineMarkerProvider(
    "mixin consumers", "Go to interfaces including this mixin", AllIcons.Actions.ShowAsTree,
) {
    override fun targets(identifier: WebIDLPsiIdentifier): List<WebIDLPsiIdentifier> {
        if (identifier.role != IdentifierRole.MIXIN) return emptyList()
        val interfaceNames = findIdentifiers(identifier.project, identifier.text)
            .filter { it.role == IdentifierRole.INCLUDES_MIXIN }
            .flatMap { it.parent.children.filterIsInstance<WebIDLPsiIdentifier>() }
            .filter { it.role == IdentifierRole.INCLUDES_INTERFACE }.map { it.text }.distinct()
        return interfaceNames.flatMap { name ->
            findIdentifiers(identifier.project, name).filter { it.role == IdentifierRole.INTERFACE }
        }
    }
}
