package dev.lukewarlow.intellijwebidlplugin

import com.intellij.formatting.*
import com.intellij.lang.ASTNode
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.util.TextRange
import com.intellij.psi.TokenType
import com.intellij.psi.codeStyle.CommonCodeStyleSettings

class WebIDLFormattingModelBuilder : FormattingModelBuilder {
    override fun createModel(context: FormattingContext): FormattingModel {
        val file = context.containingFile
        val common = context.codeStyleSettings.getCommonSettings(WebIDLLanguage)
        val rules = WebIDLFormattingRules(file.viewProvider.contents, common)
        val root = WebIDLFormattingBlocks(rules).build(file.node)
        return FormattingModelProvider.createFormattingModelForPsiFile(file, root, context.codeStyleSettings)
    }
}

private enum class FormatKind { FILE, STATEMENT, BODY, LIST, ITEM, TOKEN }

/** Formatting groups need not change the editor PSI or its reference/navigation structure. */
private class WebIDLFormatBlock(
    val kind: FormatKind,
    val rules: WebIDLFormattingRules,
    val children: List<WebIDLFormatBlock> = emptyList(),
    val token: ASTNode? = null,
    private val astNode: ASTNode? = token,
    var blockIndent: Indent = Indent.getNoneIndent(),
    val blockWrap: Wrap? = null,
    val attributeContext: Boolean = false,
    val closed: Boolean = true,
    private val range: TextRange = token?.textRange
        ?: TextRange(children.first().textRange.startOffset, children.last().textRange.endOffset),
) : ASTBlock {
    val firstToken: ASTNode? get() = token ?: children.firstOrNull()?.firstToken
    val lastToken: ASTNode? get() = token ?: children.lastOrNull()?.lastToken
    val firstText get() = firstToken?.text
    val lastText get() = lastToken?.text
    override fun getTextRange() = range
    override fun getNode() = astNode
    override fun getSubBlocks(): List<Block> = children
    override fun getWrap() = blockWrap
    override fun getIndent() = blockIndent
    override fun getAlignment(): Alignment? = null
    override fun getSpacing(child1: Block?, child2: Block): Spacing? =
        if (child1 == null) null else rules.spacing(this, child1 as WebIDLFormatBlock, child2 as WebIDLFormatBlock)
    override fun isLeaf() = children.isEmpty()
    override fun isIncomplete(): Boolean = !closed || children.lastOrNull()?.isIncomplete == true
    override fun getChildAttributes(newChildIndex: Int): ChildAttributes = ChildAttributes(when (kind) {
        FormatKind.BODY -> Indent.getNormalIndent()
        FormatKind.LIST -> Indent.getContinuationIndent()
        else -> Indent.getNoneIndent()
    }, null)
}

private class WebIDLFormattingBlocks(private val rules: WebIDLFormattingRules) {
    private val tokens = mutableListOf<ASTNode>()
    private var cursor = 0

    fun build(root: ASTNode): Block {
        fun leaves(node: ASTNode) {
            ProgressManager.checkCanceled()
            if (node.firstChildNode == null) {
                if (node.elementType != TokenType.WHITE_SPACE && node.textLength > 0) tokens.add(node)
            } else node.getChildren(null).forEach(::leaves)
        }
        leaves(root)
        return WebIDLFormatBlock(FormatKind.FILE, rules, statements(units(), false), astNode = root, range = root.textRange)
    }

    private fun leaf(node: ASTNode, attribute: Boolean) =
        WebIDLFormatBlock(FormatKind.TOKEN, rules, token = node, attributeContext = attribute)

    private fun units(close: String? = null, attribute: Boolean = false, depth: Int = 0): List<WebIDLFormatBlock> {
        val result = mutableListOf<WebIDLFormatBlock>()
        while (cursor < tokens.size) {
            ProgressManager.checkCanceled()
            val node = tokens[cursor]
            val text = node.text
            if (text == close) break
            val end = when (text) { "(" -> ")"; "[" -> "]"; "<" -> ">"; "{" -> "}"; else -> null }
            if (end == null || depth >= 128) {
                result.add(leaf(node, attribute))
                cursor++
                continue
            }
            val body = text == "{" && node.treeParent?.elementType == WebIDLStructure.BODY
            val enumBody = body && node.treeParent.treeParent?.getChildren(null)
                ?.any { it.elementType == IdentifierRole.ENUM.elementType } == true
            val previous = result.lastOrNull()?.lastText
            val listAttribute = when {
                body -> false
                text == "[" && previous != "=" -> true
                // Named argument lists inside attributes have ordinary parameter defaults.
                text == "(" && previous != "=" && previous != null && previous.matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) -> false
                else -> attribute
            }
            cursor++
            val contents = units(end, listAttribute, depth + 1)
            val closed = cursor < tokens.size && tokens[cursor].text == end
            val children = mutableListOf(leaf(node, listAttribute))
            children.addAll(if (body) statements(contents, true, enumBody) else items(contents, listAttribute))
            if (closed) children.add(leaf(tokens[cursor++], listAttribute))
            result.add(WebIDLFormatBlock(if (body) FormatKind.BODY else FormatKind.LIST, rules, children,
                astNode = if (body) node.treeParent else null, attributeContext = listAttribute, closed = closed))
        }
        return result
    }

    private fun statements(units: List<WebIDLFormatBlock>, body: Boolean, enum: Boolean = false): List<WebIDLFormatBlock> {
        val result = mutableListOf<WebIDLFormatBlock>()
        val pending = mutableListOf<WebIDLFormatBlock>()
        fun flush() {
            if (pending.isEmpty()) return
            result.add(WebIDLFormatBlock(FormatKind.STATEMENT, rules, pending.toList(),
                blockIndent = if (body) Indent.getNormalIndent() else Indent.getNoneIndent(),
                closed = pending.last().lastText == if (enum) "," else ";"))
            pending.clear()
        }
        for (unit in units) {
            if (pending.isEmpty() && WebIDLParserDefinition.COMMENTS.contains(unit.firstToken?.elementType)) {
                unit.blockIndent = if (body) Indent.getNormalIndent() else Indent.getNoneIndent()
                result.add(unit)
            } else {
                pending.add(unit)
                if (unit.kind == FormatKind.TOKEN && unit.lastText == if (enum) "," else ";") flush()
            }
        }
        flush()
        return result
    }

    private fun items(units: List<WebIDLFormatBlock>, attribute: Boolean): List<WebIDLFormatBlock> {
        val result = mutableListOf<WebIDLFormatBlock>()
        val pending = mutableListOf<WebIDLFormatBlock>()
        val wrap = Wrap.createWrap(rules.common.METHOD_PARAMETERS_WRAP, true)
        fun flush() {
            if (pending.isEmpty()) return
            result.add(WebIDLFormatBlock(FormatKind.ITEM, rules, pending.toList(),
                blockIndent = Indent.getContinuationIndent(), blockWrap = wrap, attributeContext = attribute))
            pending.clear()
        }
        for (unit in units) {
            if (unit.kind == FormatKind.TOKEN && unit.firstText == "or") flush()
            pending.add(unit)
            if (unit.kind == FormatKind.TOKEN && unit.lastText == ",") flush()
        }
        flush()
        return result
    }
}

private class WebIDLFormattingRules(private val source: CharSequence, val common: CommonCodeStyleSettings) {
    fun spacing(parent: WebIDLFormatBlock, left: WebIDLFormatBlock, right: WebIDLFormatBlock): Spacing {
        val l = left.lastText
        val r = right.firstText
        fun spaces(count: Int, keepLines: Boolean = common.KEEP_LINE_BREAKS) =
            Spacing.createSpacing(count, count, 0, keepLines, common.KEEP_BLANK_LINES_IN_CODE)
        fun newline() = Spacing.createSpacing(0, 0, 1, true,
            if (parent.kind == FormatKind.FILE) common.KEEP_BLANK_LINES_IN_DECLARATIONS else common.KEEP_BLANK_LINES_IN_CODE)
        val gapHasNewline = source.subSequence(left.textRange.endOffset, right.textRange.startOffset).any { it == '\n' || it == '\r' }
        if (left.lastToken?.elementType == WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LineComment]) return newline()
        if (parent.kind == FormatKind.BODY && l == "{" && r == "}") return spaces(0, false)
        if (parent.kind == FormatKind.FILE || parent.kind == FormatKind.BODY) {
            if (WebIDLParserDefinition.COMMENTS.contains(right.firstToken?.elementType) && !gapHasNewline && l != "{") return spaces(1)
            return newline()
        }
        if (parent.kind == FormatKind.STATEMENT && left.kind == FormatKind.LIST && left.attributeContext && left.firstText == "[" && left.closed) {
            val owner = left.firstToken?.treeParent
            val role = owner?.psi?.let(::definitionName)?.role
            if (role in setOf(IdentifierRole.INTERFACE, IdentifierRole.PARTIAL_INTERFACE, IdentifierRole.MIXIN,
                    IdentifierRole.PARTIAL_MIXIN, IdentifierRole.CALLBACK_INTERFACE)) return newline()
            if (owner?.elementType == WebIDLStructure.MEMBER) return spaces(1, true)
        }
        if (WebIDLParserDefinition.COMMENTS.contains(right.firstToken?.elementType) ||
            WebIDLParserDefinition.COMMENTS.contains(left.lastToken?.elementType)) return spaces(1, true)
        if (r in setOf(";", "?", ")", "]", ">", "...")) return spaces(0)
        if (r == ",") return spaces(if (common.SPACE_BEFORE_COMMA) 1 else 0)
        if (l == ",") return spaces(if (common.SPACE_AFTER_COMMA) 1 else 0)
        if (l == "=" || r == "=") return spaces(if (parent.attributeContext || !common.SPACE_AROUND_ASSIGNMENT_OPERATORS) 0 else 1)
        if (l in setOf("(", "[", "<", ".", "-") || r in setOf("<", ".")) return spaces(0)
        if (l == "{" && r == "}") return spaces(0)
        if (l == "{" || r == "}") return spaces(1)
        if (r == "(") {
            val last = left.lastToken
            val role = (last?.treeParent?.elementType as? WebIDLIdentifierElementType)?.role
            val attributeName = last?.treeParent?.elementType == WebIDLStructure.EXTENDED_ATTRIBUTE_NAME
            val namedCall = role == IdentifierRole.OPERATION || l == "constructor" || attributeName ||
                parent.attributeContext && role != IdentifierRole.TYPE_REFERENCE
            return spaces(if (namedCall) 0 else 1)
        }
        return spaces(1)
    }
}
