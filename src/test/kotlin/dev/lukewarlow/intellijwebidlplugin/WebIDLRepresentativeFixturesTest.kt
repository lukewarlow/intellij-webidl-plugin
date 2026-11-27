package dev.lukewarlow.intellijwebidlplugin

import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.io.File

class WebIDLRepresentativeFixturesTest : BasePlatformTestCase() {
    fun testRepresentativeFilesParseAndAllCustomTypesResolve() {
        val root = File("src/test/testData/representative")
        assertTrue(root.isDirectory)
        val files = root.walkTopDown().filter { it.extension in setOf("idl", "webidl") && it.parentFile.name != "invalid" }
            .map { myFixture.addFileToProject("representative/${it.relativeTo(root).invariantSeparatorsPath}", it.readText()) }.toList()
        assertTrue(files.size >= 12)
        for (file in files) {
            assertEmpty(file.name, PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
            for (identifier in PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)) {
                val reference = identifier.reference ?: continue
                assertNotNull("${file.name}: ${identifier.role} ${identifier.text}", reference.resolve())
            }
            for (name in PsiTreeUtil.findChildrenOfType(file, WebIDLGlobalName::class.java)) {
                val reference = name.reference as? WebIDLGlobalReference ?: continue
                assertTrue("${file.name}: Exposed=${name.text}", reference.multiResolve(false).isNotEmpty())
            }
        }
    }

    fun testInvalidFixtureKeepsDeclarationsAfterErrors() {
        val source = File("src/test/testData/representative/invalid/recovery.webidl").readText()
        val file = myFixture.configureByText(WebIDLFileType.INSTANCE, source)
        assertEquals(source, file.text)
        assertNotEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
        val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
        assertTrue(ids.any { it.text == "SampleRecoveryAfter" && it.role == IdentifierRole.INTERFACE })
        assertTrue(ids.any { it.text == "stillNamed" && it.role == IdentifierRole.OPERATION })
        assertTrue(ids.any { it.text == "argument" && it.role == IdentifierRole.ARGUMENT })
        assertTrue(ids.any { it.text == "STILL_HERE" && it.role == IdentifierRole.CONSTANT })
    }

    fun testSemanticInspectionsOnlyReportIntentionalMemberCollisions() {
        myFixture.enableInspections(WebIDLReferenceInspection(), WebIDLCyclicDefinitionInspection(),
            WebIDLDuplicateDeclarationInspection(), WebIDLExtendedAttributeInspection())
        val root = File("src/test/testData/representative")
        val files = root.walkTopDown().filter { it.extension in setOf("idl", "webidl") && it.parentFile.name != "invalid" }
            .map { myFixture.addFileToProject("representative/${it.relativeTo(root).invariantSeparatorsPath}", it.readText()) }.toList()
        for (file in files) {
            myFixture.configureFromExistingVirtualFile(file.virtualFile)
            val errors = myFixture.doHighlighting(com.intellij.lang.annotation.HighlightSeverity.ERROR)
            if (file.name == "11-name-collisions.webidl") {
                assertSize(4, errors)
                assertTrue(errors.all { it.description == "Duplicate member 'SampleValue' in 'SampleCollision'." })
            } else assertEmpty(file.name, errors)
        }
    }
}
