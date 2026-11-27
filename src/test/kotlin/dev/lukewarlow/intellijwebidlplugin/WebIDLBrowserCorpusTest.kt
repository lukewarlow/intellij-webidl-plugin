package dev.lukewarlow.intellijwebidlplugin

import com.intellij.codeInspection.InspectionManager
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiFileFactory
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.io.File

/** Opt in with -PwebidlCorpusRoots=label=/path,label=/path; never modifies browser checkouts. */
class WebIDLBrowserCorpusTest : BasePlatformTestCase() {
    fun testIndexedBrowserNavigation() {
        val roots = System.getProperty("webidl.corpus.roots", "")
        assertTrue("Supply -PwebidlCorpusRoots to run the browser corpus audit", roots.isNotBlank())
        val report = File("build/reports/browserCorpus").apply { mkdirs() }
        val summaries = mutableListOf("browser\tfiles\tcopy_ms\tfirst_lookup_ms\tsample_files\treferences\tresolved\tinspection_ms\tinspection_errors")
        val issues = mutableListOf("browser\tfile\tline\tinspection\tmessage")
        val sampleNames = setOf("node", "element", "htmlelement", "document", "window", "event", "htmlscriptelement", "xmlhttprequest", "cachestorage", "htmlallcollection", "serverglobalscope")
        for (entry in roots.split(',')) {
            val label = entry.substringBefore('=')
            val root = File(entry.substringAfter('='))
            val start = System.nanoTime()
            val files = root.walkTopDown().onEnter { it.name !in setOf(".git", "build", "target", "node_modules") }
                .filter { it.isFile && it.extension in setOf("idl", "webidl") }.sortedBy { it.path }.map { source ->
                    myFixture.addFileToProject("corpus/$label/${source.relativeTo(root).invariantSeparatorsPath}", source.readText())
                }.toList()
            val copied = System.nanoTime()
            assertNotEmpty(files)
            findWebIDLDeclarations(project, "Node", localFile = files.first())
            val indexed = System.nanoTime()
            val samples = files.filter { it.virtualFile.nameWithoutExtension.replace("_", "").lowercase() in sampleNames &&
                !it.virtualFile.path.contains("/bindings/scripts/test/") }
            assertNotEmpty(samples)
            var references = 0
            var resolved = 0
            val issueStart = issues.size
            val inspections = listOf(WebIDLReferenceInspection(), WebIDLDuplicateDeclarationInspection(), WebIDLCyclicDefinitionInspection(), WebIDLExtendedAttributeInspection())
            for (file in samples) {
                val ids = PsiTreeUtil.findChildrenOfType(file, WebIDLPsiIdentifier::class.java)
                for (id in ids) {
                    val reference = id.reference as? WebIDLReference ?: continue
                    references++
                    val target = reference.resolve() as? WebIDLPsiIdentifier ?: continue
                    resolved++
                    assertEquals(id.text, target.text)
                    assertTrue(target.role in reference.targetRoles)
                }
                val elements = PsiTreeUtil.collectElements(file) { it is WebIDLPsiIdentifier || it is WebIDLExtendedAttributeName || it is WebIDLGlobalName || it is WebIDLForwardedMemberName }
                for (inspection in inspections) {
                    val holder = ProblemsHolder(InspectionManager.getInstance(project), file, false)
                    val visitor = inspection.buildVisitor(holder, false)
                    for (element in elements) element.accept(visitor)
                    for (problem in holder.results) {
                        val line = file.text.take(problem.psiElement!!.textOffset).count { it == '\n' } + 1
                        issues.add(listOf(label, file.virtualFile.path.substringAfter("/corpus/$label/"), line.toString(), inspection.shortName, problem.descriptionTemplate)
                            .joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') })
                    }
                }
            }
            val elapsed = System.nanoTime()
            assertTrue("No real indexed references resolved for $label", resolved > 0)
            summaries.add(listOf(label, files.size, (copied - start) / 1e6, (indexed - copied) / 1e6, samples.size,
                references, resolved, (elapsed - indexed) / 1e6, issues.size - issueStart).joinToString("\t"))
            println("INDEXED_BROWSER_CORPUS ${summaries.last()}")
            val copiedRoot = files.first().virtualFile.fileSystem.findFileByPath(files.first().virtualFile.path.substringBefore("/corpus/") + "/corpus/$label")!!
            com.intellij.openapi.command.WriteCommandAction.runWriteCommandAction(project) { copiedRoot.delete(this) }
        }
        File(report, "indexed-summary.tsv").writeText(summaries.joinToString("\n") + "\n")
        File(report, "indexed-issues.tsv").writeText(issues.joinToString("\n") + "\n")
    }

    fun testBrowserCorpus() {
        val roots = System.getProperty("webidl.corpus.roots", "")
        assertTrue("Supply -PwebidlCorpusRoots to run the browser corpus audit", roots.isNotBlank())
        val report = File("build/reports/browserCorpus").apply { mkdirs() }
        val summaries = mutableListOf("browser\tfiles\tbytes\tparse_ms\tindex_ms\tparse_p95_ms\tparse_max_ms\tsyntax_errors\tattribute_errors\tpreprocessor_files")
        val issues = mutableListOf("browser\tfile\tline\tcategory\tmessage\tsource")
        for (entry in roots.split(',')) {
            val label = entry.substringBefore('=')
            val root = File(entry.substringAfter('='))
            assertTrue(root.absolutePath, root.isDirectory)
            val files = root.walkTopDown().onEnter { it.name !in setOf(".git", "build", "target", "node_modules") }
                .filter { it.isFile && it.extension in setOf("idl", "webidl") }.sortedBy { it.path }.toList()
            assertNotEmpty(files)
            var bytes = 0L
            var indexNs = 0L
            var syntax = 0
            var attributes = 0
            var preprocessorFiles = 0
            val parseTimes = mutableListOf<Long>()
            val declarationCounts = mutableMapOf<String, Int>()
            val primaryCounts = mutableMapOf<String, Int>()
            val references = mutableListOf<List<String>>()
            val globals = mutableSetOf<String>()
            val exposures = mutableListOf<List<String>>()
            for (sourceFile in files) {
                val source = sourceFile.readText()
                bytes += sourceFile.length()
                val preprocessor = source.lineSequence().any { it.trimStart().startsWith('#') }
                if (preprocessor) preprocessorFiles++
                val relative = sourceFile.relativeTo(root).invariantSeparatorsPath
                fun record(offset: Int, category: String, message: String) {
                    val line = source.take(offset).count { it == '\n' } + 1
                    val snippet = source.substring(offset.coerceAtMost(source.length)).lineSequence().first().take(120)
                    issues.add(listOf(label, relative, line.toString(), category, message, snippet).joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') })
                }
                val start = System.nanoTime()
                val psi = PsiFileFactory.getInstance(project).createFileFromText(sourceFile.name, WebIDLFileType.INSTANCE, source, 0, true)
                assertEquals("Source preservation: $relative", source, psi.text)
                val errors = PsiTreeUtil.findChildrenOfType(psi, PsiErrorElement::class.java)
                parseTimes.add(System.nanoTime() - start)
                syntax += errors.size
                for (error in errors) record(error.textOffset, if (preprocessor) "syntax-with-preprocessor" else "syntax", error.errorDescription)
                val holder = ProblemsHolder(InspectionManager.getInstance(project), psi, false)
                val visitor = WebIDLExtendedAttributeInspection().buildVisitor(holder, false)
                for (attribute in PsiTreeUtil.findChildrenOfType(psi, WebIDLExtendedAttributeName::class.java)) attribute.accept(visitor)
                attributes += holder.results.size
                for (problem in holder.results) record(problem.psiElement!!.textOffset, "attribute", problem.descriptionTemplate)
                for (identifier in PsiTreeUtil.findChildrenOfType(psi, WebIDLPsiIdentifier::class.java)) {
                    if (identifier.role in WebIDLPsiIdentifier.DECLARATIONS) {
                        val key = "${identifier.role}:${identifier.text}"
                        declarationCounts[key] = declarationCounts.getOrDefault(key, 0) + 1
                        if (!webIDLIsForwardInterface(identifier)) primaryCounts[key] = primaryCounts.getOrDefault(key, 0) + 1
                    }
                    val reference = identifier.reference as? WebIDLReference ?: continue
                    val line = source.take(identifier.textOffset).count { it == '\n' } + 1
                    references.add(listOf(relative, line.toString(), identifier.role.name, identifier.text,
                        reference.targetRoles.joinToString(",") { it.name }))
                }
                for (name in PsiTreeUtil.findChildrenOfType(psi, WebIDLGlobalName::class.java)) {
                    if (name.node.elementType == WebIDLStructure.GLOBAL_NAME && definitionName(name.parent)?.role == IdentifierRole.INTERFACE)
                        globals.add(name.text)
                    if (name.node.elementType == WebIDLStructure.EXPOSED_GLOBAL_NAME && name.text != "*")
                        exposures.add(listOf(relative, (source.take(name.textOffset).count { it == '\n' } + 1).toString(), name.text))
                }
                val indexStart = System.nanoTime()
                WebIDLDeclarationIndex.indexText(source)
                indexNs += System.nanoTime() - indexStart
            }
            val unresolved = references.filter { ref -> ref[4].split(',').none { "$it:${ref[3]}" in declarationCounts } }
            File(report, "$label-unresolved.tsv").writeText((listOf("file\tline\trole\tname\texpected_roles") + unresolved.map { it.joinToString("\t") }).joinToString("\n") + "\n")
            File(report, "$label-globals.tsv").writeText((listOf("file\tline\tglobal") + exposures.filter { it[2] !in globals }.map { it.joinToString("\t") }).joinToString("\n") + "\n")
            File(report, "$label-primary-collisions.tsv").writeText((listOf("role_name\tcount") + primaryCounts.filterValues { it > 1 }.map { "${it.key}\t${it.value}" }).joinToString("\n") + "\n")
            val sorted = parseTimes.sorted()
            val summary = listOf(label, files.size, bytes, sorted.sum() / 1e6, indexNs / 1e6,
                sorted[((sorted.size - 1) * .95).toInt()] / 1e6, sorted.last() / 1e6, syntax, attributes, preprocessorFiles).joinToString("\t")
            println("BROWSER_CORPUS $summary; unresolved_catalog=${unresolved.size}")
            summaries.add(summary)
        }
        File(report, "summary.tsv").writeText(summaries.joinToString("\n") + "\n")
        File(report, "issues.tsv").writeText(issues.joinToString("\n") + "\n")
    }
}
