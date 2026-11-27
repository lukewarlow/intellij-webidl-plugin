package dev.lukewarlow.intellijwebidlplugin

import com.intellij.icons.AllIcons
import com.intellij.navigation.ItemPresentation
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import javax.swing.Icon

val WEBIDL_PARTIAL_ROLES = setOf(IdentifierRole.PARTIAL_INTERFACE, IdentifierRole.PARTIAL_DICTIONARY,
    IdentifierRole.PARTIAL_MIXIN, IdentifierRole.PARTIAL_NAMESPACE)
val WEBIDL_SYMBOL_ROLES = WebIDLPsiIdentifier.DECLARATIONS + WEBIDL_PARTIAL_ROLES +
    (WebIDLPsiIdentifier.MEMBER_DECLARATIONS - IdentifierRole.ARGUMENT)
val WEBIDL_CLASS_ROLES = WebIDLPsiIdentifier.DECLARATIONS - IdentifierRole.NAMESPACE

internal fun definitionName(definition: PsiElement): WebIDLPsiIdentifier? = definition.children
    .filterIsInstance<WebIDLPsiIdentifier>().firstOrNull { it.role in WebIDLPsiIdentifier.DECLARATIONS || it.role in WEBIDL_PARTIAL_ROLES }

internal fun memberName(member: PsiElement): WebIDLPsiIdentifier? = member.children
    .filterIsInstance<WebIDLPsiIdentifier>().firstOrNull { it.role in WebIDLPsiIdentifier.MEMBER_DECLARATIONS && it.role != IdentifierRole.ARGUMENT }

internal fun webIDLSignature(element: PsiElement): String {
    if (element is PsiFile) return element.name
    val identifier = element as? WebIDLPsiIdentifier
    if (identifier?.role == IdentifierRole.ARGUMENT) return identifier.name
    val owner = identifier?.parent ?: element
    // Remove complete leading extended-attribute lists from the display, keeping source untouched.
    val lexer = WebIDLLexerProvider()
    lexer.start(owner.text)
    var brackets = 0
    var start = 0
    while (lexer.tokenType != null) {
        val text = lexer.tokenText
        if (text == "[") brackets++
        else if (text == "]") brackets--
        else if (brackets == 0 && lexer.tokenType != com.intellij.psi.TokenType.WHITE_SPACE &&
            !WebIDLParserDefinition.COMMENTS.contains(lexer.tokenType)) { start = lexer.tokenStart; break }
        lexer.advance()
    }
    val body = owner.children.firstOrNull { it.node.elementType == WebIDLStructure.BODY }
    val end = if (body != null) body.textOffset - owner.textOffset else owner.textLength
    return owner.text.substring(start, end).trim().removeSuffix(";").trim().replace(Regex("\\s+"), " ")
}

internal fun webIDLPresentation(element: PsiElement): ItemPresentation = object : ItemPresentation {
    override fun getPresentableText() = webIDLSignature(element)
    override fun getLocationString(): String? {
        if (element is PsiFile) return null
        val definition = PsiTreeUtil.findFirstParent(element) { it.node.elementType == WebIDLStructure.DEFINITION }
        val owner = definition?.let(::definitionName)
        return listOfNotNull(owner?.name?.takeIf { element !== owner }, element.containingFile?.name).joinToString(" — ")
    }
    override fun getIcon(unused: Boolean): Icon = when ((element as? WebIDLPsiIdentifier)?.role) {
        IdentifierRole.INTERFACE, IdentifierRole.PARTIAL_INTERFACE, IdentifierRole.CALLBACK_INTERFACE -> AllIcons.Nodes.Interface
        IdentifierRole.MIXIN, IdentifierRole.PARTIAL_MIXIN -> AllIcons.Nodes.Include
        IdentifierRole.ENUM -> AllIcons.Nodes.Enum
        IdentifierRole.NAMESPACE, IdentifierRole.PARTIAL_NAMESPACE -> AllIcons.Nodes.Package
        IdentifierRole.OPERATION, IdentifierRole.CALLBACK -> AllIcons.Nodes.Method
        IdentifierRole.CONSTANT -> AllIcons.Nodes.Constant
        IdentifierRole.ATTRIBUTE, IdentifierRole.DICTIONARY_MEMBER -> AllIcons.Nodes.Field
        IdentifierRole.ARGUMENT -> AllIcons.Nodes.Parameter
        else -> if (element is PsiFile) WebIDLFileType.INSTANCE.icon else AllIcons.Nodes.Class
    }
}
