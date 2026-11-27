package dev.lukewarlow.intellijwebidlplugin

import com.intellij.model.Pointer
import com.intellij.platform.backend.documentation.DocumentationResult
import com.intellij.platform.backend.documentation.DocumentationTarget
import com.intellij.platform.backend.documentation.DocumentationTargetProvider
import com.intellij.platform.backend.presentation.TargetPresentation
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.PsiPolyVariantReference
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.openapi.util.text.StringUtil

class WebIDLDocumentationTargetProvider : DocumentationTargetProvider {
    override fun documentationTargets(file: PsiFile, offset: Int): List<DocumentationTarget> {
        val element = file.findElementAt(offset) ?: return emptyList()
        val attribute = element.parent as? WebIDLExtendedAttributeName
        attribute?.specUrl?.let { return listOf(KeywordDocumentationTarget(attribute, it)) }
        val builtin = element.parent as? WebIDLBuiltinType
        if (element !is PsiWhiteSpace && !WebIDLParserDefinition.COMMENTS.contains(element.node.elementType))
            builtin?.specUrl?.let { return listOf(KeywordDocumentationTarget(builtin, it)) }
        val named = element.parent as? WebIDLPsiIdentifier
        if (named != null && (named.role in WEBIDL_SYMBOL_ROLES || named.role == IdentifierRole.ARGUMENT))
            return listOf(WebIDLDeclarationDocumentationTarget(named))
        val reference = file.findReferenceAt(offset)
        val targets = if (reference is PsiPolyVariantReference) reference.multiResolve(false).mapNotNull { it.element }
            else listOfNotNull(reference?.resolve())
        val declarations = targets.filterIsInstance<WebIDLPsiIdentifier>()
        if (declarations.isNotEmpty()) return declarations.distinct().map(::WebIDLDeclarationDocumentationTarget)
        val type = element.node?.elementType

        if (type !is WebIDLTokenType) return emptyList()

        return when (type.tokenId) {
            WebIDLTokens.Interface -> listOf(KeywordDocumentationTarget(element, "https://webidl.spec.whatwg.org/#idl-interfaces"))
            WebIDLTokens.Dictionary -> listOf(KeywordDocumentationTarget(element, "https://webidl.spec.whatwg.org/#idl-dictionaries"))
            WebIDLTokens.Typedef -> listOf(KeywordDocumentationTarget(element, "https://webidl.spec.whatwg.org/#idl-typedefs"))
            else -> return emptyList()
        }
    }
}

class WebIDLDeclarationDocumentationTarget(private val declaration: WebIDLPsiIdentifier) : DocumentationTarget {
    override fun computePresentation(): TargetPresentation = TargetPresentation.builder(webIDLSignature(declaration)).presentation()

    override fun computeDocumentation(): DocumentationResult = DocumentationResult.documentation(webIDLDeclarationDocumentation(declaration))

    override fun createPointer(): Pointer<out DocumentationTarget> {
        val pointer = SmartPointerManager.createPointer(declaration)
        return Pointer { pointer.element?.let(::WebIDLDeclarationDocumentationTarget) }
    }
}

internal fun webIDLDeclarationDocumentation(declaration: WebIDLPsiIdentifier): String {
    fun escape(text: String) = StringUtil.escapeXmlEntities(text)
    val signature = if (declaration.role == IdentifierRole.ARGUMENT) webIDLArgumentText(declaration) else webIDLSignature(declaration)
    val definition = PsiTreeUtil.findFirstParent(declaration) { it.node.elementType == WebIDLStructure.DEFINITION }
    val owner = definition?.let(::definitionName)?.takeIf { it !== declaration }
    val location = listOfNotNull(owner?.name, declaration.containingFile.name).joinToString(" — ")
    val commentOwner = if (declaration.role == IdentifierRole.ARGUMENT) null else declaration.parent
    val comments = mutableListOf<String>()
    var previous = commentOwner?.prevSibling
    while (previous != null) {
        if (previous is PsiWhiteSpace) {
            if (previous.text.count { it == '\n' } > 1) break
        } else if (WebIDLParserDefinition.COMMENTS.contains(previous.node.elementType)) {
            // A comment after the preceding declaration belongs to that declaration.
            if (previous.prevSibling is PsiWhiteSpace && !previous.prevSibling.text.contains('\n') &&
                previous.prevSibling.prevSibling != null) break
            comments.add(0, previous.text.removePrefix("//").removePrefix("/*").removeSuffix("*/")
                .lines().joinToString("\n") { it.trim().removePrefix("*").trimStart() }.trim())
        } else break
        previous = previous.prevSibling
    }
    return buildString {
        append("<div class='definition'><pre>${escape(signature)}</pre></div>")
        append("<div class='bottom'>${escape(location)}</div>")
        val exposure = webIDLExposureNames(declaration)
        if (exposure.isNotEmpty()) append("<p>Exposed: ${escape(exposure.joinToString(", "))}</p>")
        val globals = declaration.parent.children.filterIsInstance<WebIDLGlobalName>()
            .filter { it.node.elementType == WebIDLStructure.GLOBAL_NAME }.map { it.text }
        if (globals.isNotEmpty()) append("<p>Global names: ${escape(globals.joinToString(", "))}</p>")
        if (comments.isNotEmpty()) append("<div class='content'>${escape(comments.joinToString("\n")).replace("\n", "<br>")}</div>")
    }
}

class KeywordDocumentationTarget(
    private val element: PsiElement,
    private val specURL: String
) : DocumentationTarget {
    override fun computePresentation(): TargetPresentation {
        return TargetPresentation.builder(element.text)
            .presentation()
    }

    override fun computeDocumentation(): DocumentationResult {
        return DocumentationResult.documentation("""<p><a href="$specURL" target="_blank">Read the spec</a></p>""")
    }

    override fun createPointer(): Pointer<out DocumentationTarget> {
        val pointer = SmartPointerManager.createPointer(element)
        val url = specURL
        return Pointer { pointer.element?.let { KeywordDocumentationTarget(it, url) } }
    }
}
