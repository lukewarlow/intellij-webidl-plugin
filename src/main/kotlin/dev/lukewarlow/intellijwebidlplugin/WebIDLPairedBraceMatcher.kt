package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lang.BracePair
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType

class WebIDLPairedBraceMatcher : PairedBraceMatcher {
    override fun getPairs(): Array<BracePair> = arrayOf(
        BracePair(WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LBrace]!!, WebIDLElementTypes.tokenTypeMap[WebIDLTokens.RBrace]!!, true),
        BracePair(WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LParen]!!, WebIDLElementTypes.tokenTypeMap[WebIDLTokens.RParen]!!, false),
        BracePair(WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LBracket]!!, WebIDLElementTypes.tokenTypeMap[WebIDLTokens.RBracket]!!, false),
        BracePair(WebIDLElementTypes.tokenTypeMap[WebIDLTokens.LGeneric]!!, WebIDLElementTypes.tokenTypeMap[WebIDLTokens.RGeneric]!!, false),
    )

    override fun isPairedBracesAllowedBeforeType(lbraceType: IElementType, contextType: IElementType?): Boolean {
        return true
    }

    override fun getCodeConstructStart(file: PsiFile?, openingBraceOffset: Int): Int = openingBraceOffset
}
