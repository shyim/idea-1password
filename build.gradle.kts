import org.jetbrains.changelog.Changelog
import org.jetbrains.changelog.markdownToHTML
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

fun properties(key: String) = project.findProperty(key).toString()

plugins {
    // Java support
    id("java")
    // Kotlin support
    id("org.jetbrains.kotlin.jvm") version "2.5.0"
    // IntelliJ Platform Gradle Plugin
    id("org.jetbrains.intellij.platform") version "2.20.1"
    // Gradle Changelog Plugin
    id("org.jetbrains.changelog") version "2.5.0"
    // Gradle Qodana Plugin
    id("org.jetbrains.qodana") version "2026.3.4"
}

group = properties("pluginGroup")
version = properties("pluginVersion")

// Configure project's dependencies
repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    implementation("org.codehaus.jettison:jettison:1.5.8")
    testImplementation("junit:junit:4.13.2")

    // IntelliJ Platform Gradle Plugin Dependencies Extension - read more: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html
    intellijPlatform {
        intellijIdea(properties("platformVersion"))

        // Plugin Dependencies. Uses `platformPlugins` property from the gradle.properties file.
        val (marketplace, bundled) = properties("platformPlugins").split(',').map(String::trim).filter(String::isNotEmpty)
            .partition { ':' in it }
        plugins(marketplace)
        bundledPlugins(bundled)

        testFramework(TestFrameworkType.Platform)
        // Only the tests need the XML module.
        testBundledPlugin("com.intellij.modules.xml")
    }
}

// Set the JVM language level used to compile sources and generate files - Java 25 is required since 2026.2
kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
    compilerOptions {
        // The oldest supported IDE bundles this Kotlin standard library.
        apiVersion.set(KotlinVersion.KOTLIN_2_4)
    }
}

// Configure IntelliJ Platform Gradle Plugin - read more: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-extension.html
intellijPlatform {
    pluginConfiguration {
        version.set(properties("pluginVersion"))

        ideaVersion {
            sinceBuild.set(properties("pluginSinceBuild"))
            untilBuild.set(properties("pluginUntilBuild").ifEmpty { null }.let { provider { it } })
        }

        // Extract the <!-- Plugin description --> section from README.md and provide for the plugin's manifest
        description.set(
            projectDir.resolve("README.md").readText().lines().run {
                val start = "<!-- Plugin description -->"
                val end = "<!-- Plugin description end -->"

                if (!containsAll(listOf(start, end))) {
                    throw GradleException("Plugin description section not found in README.md:\n$start ... $end")
                }
                subList(indexOf(start) + 1, indexOf(end))
            }.joinToString("\n").run { markdownToHTML(this) }
        )

        // Get the latest available change notes from the changelog file
        changeNotes.set(provider {
            changelog.run {
                val item = getOrNull(properties("pluginVersion")) ?: getOrNull(unreleasedTerm.get()) ?: getLatest()
                renderItem(item.withHeader(false), Changelog.OutputType.HTML)
            }
        })
    }

    signing {
        certificateChain.set(providers.environmentVariable("CERTIFICATE_CHAIN"))
        privateKey.set(providers.environmentVariable("PRIVATE_KEY"))
        password.set(providers.environmentVariable("PRIVATE_KEY_PASSWORD"))
    }

    publishing {
        token.set(providers.environmentVariable("PUBLISH_TOKEN"))
        // pluginVersion is based on the SemVer (https://semver.org) and supports pre-release labels, like 2.1.7-alpha.3
        // Specify pre-release label to publish the plugin in a custom Release Channel automatically. Read more:
        // https://plugins.jetbrains.com/docs/intellij/deployment.html#specifying-a-release-channel
        channels.set(listOf(properties("pluginVersion").split('-').getOrElse(1) { "default" }.split('.').first()))
    }

    pluginVerification {
        ides {
            recommended()
        }
    }
}

// Configure Gradle Changelog Plugin - read more: https://github.com/JetBrains/gradle-changelog-plugin
changelog {
    version.set(properties("pluginVersion"))
    groups.set(emptyList())
    // Keeps the `[version]` headings of CHANGELOG.md. The default headings drop the brackets and add a date.
    header.set(version.map { "[$it]" })
    unreleasedTerm.set("[Unreleased]")
    combinePreReleases.set(false)
}

// Configure Gradle Qodana Plugin - read more: https://github.com/JetBrains/gradle-qodana-plugin
qodana {
    cachePath.set(projectDir.resolve(".qodana").canonicalPath)
}

// Configure UI tests plugin
// Read more: https://github.com/JetBrains/intellij-ui-test-robot
intellijPlatformTesting.runIde.register("runIdeForUiTests") {
    task {
        jvmArgumentProviders.add(CommandLineArgumentProvider {
            listOf(
                "-Drobot-server.port=8082",
                "-Dide.mac.message.dialogs.as.sheets=false",
                "-Djb.privacy.policy.text=<!--999.999-->",
                "-Djb.consents.confirmation.enabled=false",
            )
        })
    }
    plugins {
        robotServerPlugin()
    }
}

tasks {
    wrapper {
        gradleVersion = properties("gradleVersion")
    }

    // Without link references, the Changelog plugin drops the brackets of released headings.
    patchChangelog {
        doLast {
            val changelogFile = outputFile.get().asFile
            changelogFile.writeText(changelogFile.readText().replace(Regex("(?m)^## (\\d+\\.\\d+\\.\\d+\\S*)"), "## [$1]"))
        }
    }

    // A publish must carry the patched changelog and pass the structure check.
    publishPlugin {
        dependsOn("patchChangelog", "verifyPluginStructure")
    }

    // `verifyPlugin` does not run these two tasks by itself.
    verifyPlugin {
        dependsOn("verifyPluginStructure", "verifyPluginProjectConfiguration")
    }
}
