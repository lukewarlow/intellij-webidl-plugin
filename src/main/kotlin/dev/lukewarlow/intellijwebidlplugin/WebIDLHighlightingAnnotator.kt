package dev.lukewarlow.intellijwebidlplugin

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.project.DumbAware
import com.intellij.psi.PsiElement

/** Colour declarations by their syntactic role, without resolution or project index queries. */
class WebIDLHighlightingAnnotator : Annotator, DumbAware {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        val key = when (element) {
            is WebIDLPsiIdentifier -> when (element.role) {
                IdentifierRole.ATTRIBUTE, IdentifierRole.DICTIONARY_MEMBER -> WebIDLSyntaxHighlightingColors.FIELD
                IdentifierRole.OPERATION -> WebIDLSyntaxHighlightingColors.OPERATION
                IdentifierRole.ARGUMENT -> WebIDLSyntaxHighlightingColors.PARAMETER
                IdentifierRole.CONSTANT -> WebIDLSyntaxHighlightingColors.CONSTANT
                else -> WebIDLSyntaxHighlightingColors.TYPE
            }
            is WebIDLExtendedAttributeName -> WebIDLSyntaxHighlightingColors.EXTENDED_ATTRIBUTE
            is WebIDLGlobalName -> if (element.text != "*") WebIDLSyntaxHighlightingColors.GLOBAL else null
            is WebIDLForwardedMemberName -> WebIDLSyntaxHighlightingColors.FIELD
            // Standard built-ins already have lexical colours, including keyword-style primitives.
            is WebIDLBuiltinType -> if (element.text == "UTF8String") WebIDLSyntaxHighlightingColors.TYPE else null
            else -> null
        } ?: return
        holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(element).textAttributes(key).create()
    }
}
