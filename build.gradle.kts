import org.jetbrains.changelog.Changelog
import org.jetbrains.changelog.markdownToHTML
import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    alias(libs.plugins.kotlin)
    alias(libs.plugins.intelliJPlatform)
    alias(libs.plugins.changelog)
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

kotlin { jvmToolchain(25) }

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

dependencies {
    testImplementation(libs.junit)
    intellijPlatform {
        val localIdePath = providers.gradleProperty("localIdePath")
        if (localIdePath.isPresent) local(localIdePath) else intellijIdea(providers.gradleProperty("platformVersion"))
        testFramework(TestFrameworkType.Platform)
    }
}

intellijPlatform {
    pluginConfiguration {
        name = providers.gradleProperty("pluginName")
        version = providers.gradleProperty("pluginVersion")
        description = providers.fileContents(layout.projectDirectory.file("README.md")).asText.map {
            markdownToHTML(it.substringAfter("<!-- Plugin description -->").substringBefore("<!-- Plugin description end -->").trim())
        }
        val changelog = project.changelog
        changeNotes = providers.gradleProperty("pluginVersion").map { pluginVersion ->
            with(changelog) {
                renderItem((getOrNull(pluginVersion) ?: getUnreleased()).withHeader(false).withEmptySections(false), Changelog.OutputType.HTML)
            }
        }
        ideaVersion { sinceBuild = providers.gradleProperty("pluginSinceBuild") }
    }
    signing {
        certificateChain = providers.environmentVariable("CERTIFICATE_CHAIN")
        privateKey = providers.environmentVariable("PRIVATE_KEY")
        password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
    }
    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
        channels = providers.gradleProperty("pluginVersion").map {
            listOf(it.substringAfter('-', "").substringBefore('.').ifEmpty { "default" })
        }
    }
    pluginVerification { ides { current() } }
}

changelog {
    groups.empty()
    versionPrefix = ""
    repositoryUrl = providers.gradleProperty("pluginRepositoryUrl")
}

tasks.publishPlugin { dependsOn(tasks.patchChangelog) }

tasks.test {
    val corpusRoots = providers.gradleProperty("webidlCorpusRoots").getOrElse("")
    systemProperty("webidl.corpus.roots", corpusRoots)
    if (corpusRoots.isBlank()) exclude("**/WebIDLBrowserCorpusTest.class")
}
