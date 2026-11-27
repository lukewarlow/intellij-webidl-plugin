package dev.lukewarlow.intellijwebidlplugin

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.extapi.psi.PsiFileBase
import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.*
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

class WebIDLParserDefinition : ParserDefinition {
    companion object {
        val FILE = IFileElementType(WebIDLLanguage)
        val COMMENTS = TokenSet.create(*listOf(WebIDLTokens.LineComment, WebIDLTokens.BlockComment)
            .map { WebIDLElementTypes.tokenTypeMap.getValue(it) }.toTypedArray())
        val WHITESPACE = TokenSet.WHITE_SPACE
        val STRINGS = TokenSet.create(WebIDLElementTypes.tokenTypeMap.getValue(WebIDLTokens.String))
        val IDENTIFIERS = TokenSet.create(WebIDLElementTypes.tokenTypeMap.getValue(WebIDLTokens.Identifier),
            WebIDLElementTypes.tokenTypeMap.getValue(WebIDLTokens.Constant))
    }
    override fun createLexer(project: Project?) = WebIDLLexerProvider()
    override fun createParser(project: Project?) = WebIDLPsiParser()
    override fun getFileNodeType() = FILE
    override fun getWhitespaceTokens() = WHITESPACE
    override fun getCommentTokens() = COMMENTS
    override fun getStringLiteralElements() = STRINGS
    override fun createFile(viewProvider: FileViewProvider): PsiFile = WebIDLPsiFile(viewProvider)
    override fun createElement(node: ASTNode): PsiElement = when (node.elementType) {
        is WebIDLIdentifierElementType -> WebIDLPsiIdentifier(node)
        WebIDLStructure.BODY -> WebIDLBlockBodyPsiElement(node)
        WebIDLStructure.EXTENDED_ATTRIBUTE_NAME -> WebIDLExtendedAttributeName(node)
        WebIDLStructure.GLOBAL_NAME, WebIDLStructure.EXPOSED_GLOBAL_NAME -> WebIDLGlobalName(node)
        WebIDLStructure.FORWARDED_MEMBER_NAME -> WebIDLForwardedMemberName(node)
        WebIDLStructure.BUILTIN_TYPE -> WebIDLBuiltinType(node)
        else -> ASTWrapperPsiElement(node)
    }
    override fun spaceExistenceTypeBetweenTokens(left: ASTNode, right: ASTNode) = ParserDefinition.SpaceRequirements.MAY
}

class WebIDLPsiFile(viewProvider: FileViewProvider) : PsiFileBase(viewProvider, WebIDLLanguage) {
    override fun getFileType() = WebIDLFileType.INSTANCE
    override fun toString() = "WebIDL File"
}

/** Element types describe syntax, never file-specific data. They must not be allocated during parsing. */
class WebIDLTokenType(val name: String, val tokenId: Int) : IElementType(name, WebIDLLanguage)
class WebIDLIdentifierElementType(val role: IdentifierRole) : IElementType(role.name, WebIDLLanguage)
enum class IdentifierRole {
    INTERFACE, DICTIONARY, MIXIN, NAMESPACE, ENUM, TYPEDEF, CALLBACK, CALLBACK_INTERFACE,
    PARTIAL_INTERFACE, PARTIAL_DICTIONARY, PARTIAL_MIXIN, PARTIAL_NAMESPACE,
    INTERFACE_PARENT, DICTIONARY_PARENT, INCLUDES_INTERFACE, INCLUDES_MIXIN, ATTRIBUTE,
    TYPE_REFERENCE, OPERATION, ARGUMENT, CONSTANT, DICTIONARY_MEMBER;
    val elementType = WebIDLIdentifierElementType(this)
}
object WebIDLStructure {
    val DEFINITION = IElementType("Definition", WebIDLLanguage)
    val BODY = IElementType("BlockBody", WebIDLLanguage)
    val MEMBER = IElementType("Member", WebIDLLanguage)
    val EXTENDED_ATTRIBUTE_NAME = IElementType("ExtendedAttributeName", WebIDLLanguage)
    val GLOBAL_NAME = IElementType("GlobalName", WebIDLLanguage)
    val EXPOSED_GLOBAL_NAME = IElementType("ExposedGlobalName", WebIDLLanguage)
    val FORWARDED_MEMBER_NAME = IElementType("ForwardedMemberName", WebIDLLanguage)
    val BUILTIN_TYPE = IElementType("BuiltinType", WebIDLLanguage)
}
class WebIDLBlockBodyPsiElement(node: ASTNode) : ASTWrapperPsiElement(node)

class WebIDLPsiIdentifier(node: ASTNode) : ASTWrapperPsiElement(node), PsiNameIdentifierOwner {
    val role get() = (node.elementType as WebIDLIdentifierElementType).role
    override fun getName() = text
    override fun getNameIdentifier(): PsiElement = this
    override fun getPresentation() = webIDLPresentation(this)
    override fun setName(name: String): PsiElement {
        if (!Regex("[_-]?[A-Za-z][0-9A-Za-z_-]*").matches(name))
            throw com.intellij.util.IncorrectOperationException("Invalid WebIDL identifier: $name")
        val source = when (role) {
            IdentifierRole.ATTRIBUTE -> "interface Rename { attribute long $name; };"
            IdentifierRole.OPERATION -> "interface Rename { undefined $name(); };"
            IdentifierRole.ARGUMENT -> "callback Rename = undefined (long $name);"
            IdentifierRole.CONSTANT -> "interface Rename { const long $name = 0; };"
            IdentifierRole.DICTIONARY_MEMBER -> "dictionary Rename { long $name; };"
            else -> "interface $name {};"
        }
        val file = PsiFileFactory.getInstance(project).createFileFromText("rename.webidl", WebIDLFileType.INSTANCE, source)
        val expectedRole = if (role in MEMBER_DECLARATIONS) role else IdentifierRole.INTERFACE
        val identifier = com.intellij.psi.util.PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
            .firstOrNull { it.text == name && it.role == expectedRole }
            ?: throw com.intellij.util.IncorrectOperationException("Invalid WebIDL identifier: $name")
        firstChild.replace(identifier.firstChild)
        return this
    }
    override fun getReference(): PsiReference? = when {
        webIDLIsForwardInterface(this) -> WebIDLForwardDeclarationReference(this)
        role in DECLARATIONS || role in MEMBER_DECLARATIONS -> null
        else -> WebIDLReference(this)
    }
    companion object {
        val DECLARATIONS = setOf(IdentifierRole.INTERFACE, IdentifierRole.DICTIONARY, IdentifierRole.MIXIN,
            IdentifierRole.NAMESPACE, IdentifierRole.ENUM, IdentifierRole.TYPEDEF, IdentifierRole.CALLBACK, IdentifierRole.CALLBACK_INTERFACE)
        val MEMBER_DECLARATIONS = setOf(IdentifierRole.ATTRIBUTE, IdentifierRole.OPERATION, IdentifierRole.ARGUMENT,
            IdentifierRole.CONSTANT, IdentifierRole.DICTIONARY_MEMBER)
    }
}

class WebIDLForwardDeclarationReference(element: WebIDLPsiIdentifier) : PsiReferenceBase<WebIDLPsiIdentifier>(element, TextRange(0, element.textLength)) {
    override fun resolve(): PsiElement? = findWebIDLDeclarations(element.project, element.text, setOf(IdentifierRole.INTERFACE), element.containingFile)
        .firstOrNull { !webIDLIsForwardInterface(it) }
    override fun handleElementRename(newElementName: String): PsiElement = element.setName(newElementName)
    override fun getVariants(): Array<Any> = emptyArray()
}

class WebIDLReference(element: WebIDLPsiIdentifier) : PsiReferenceBase<WebIDLPsiIdentifier>(element, TextRange(0, element.textLength)) {
    val targetRoles: Set<IdentifierRole>
        get() = when (element.role) {
            IdentifierRole.INTERFACE_PARENT, IdentifierRole.PARTIAL_INTERFACE, IdentifierRole.INCLUDES_INTERFACE -> setOf(IdentifierRole.INTERFACE)
            IdentifierRole.DICTIONARY_PARENT, IdentifierRole.PARTIAL_DICTIONARY -> setOf(IdentifierRole.DICTIONARY)
            IdentifierRole.PARTIAL_MIXIN, IdentifierRole.INCLUDES_MIXIN -> setOf(IdentifierRole.MIXIN)
            IdentifierRole.PARTIAL_NAMESPACE -> setOf(IdentifierRole.NAMESPACE)
            else -> WebIDLPsiIdentifier.DECLARATIONS - setOf(IdentifierRole.MIXIN, IdentifierRole.NAMESPACE)
        }
    override fun resolve(): PsiElement? = findWebIDLDeclarations(element.project, element.text, targetRoles, element.containingFile).firstOrNull()
    override fun handleElementRename(newElementName: String): PsiElement = element.setName(newElementName)
    override fun getVariants(): Array<Any> = emptyArray()
}
