import org.gradle.api.tasks.bundling.Zip

plugins {
    java
    jacoco
    id("com.diffplug.spotless") version "8.12.0"
    id("org.sonarqube") version "7.2.2.6593"
}

group = "org.comixedproject"

// Version selection:
// 1. Explicit -Pversion supplied on the Gradle command line.
// 2. Exact Git tag on the current commit.
// 3. Development version from gradle.properties.
val explicitVersion = gradle.startParameter.projectProperties["version"]

val gitTag = providers.exec {
    workingDir(layout.projectDirectory)
    commandLine("git", "describe", "--tags", "--exact-match", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.get().trim()

val taggedVersion = gitTag
    .takeIf { it.isNotBlank() }
    ?.removePrefix("v")

version = explicitVersion
    ?: taggedVersion
            ?: providers.gradleProperty("version").get()

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(
            providers.gradleProperty("javaVersion").get().toInt()
        )
    }
}

repositories {
    mavenCentral()

    maven {
        name = "centralPortalSnapshots"
        url = uri("https://central.sonatype.com/repository/maven-snapshots/")

        mavenContent {
            snapshotsOnly()
        }
    }
}

configurations {
    create("provided")

    compileOnly {
        extendsFrom(configurations["provided"])
    }

    testImplementation {
        extendsFrom(configurations["provided"])
    }

    create("distributionRuntime") {
        isCanBeConsumed = false
        isCanBeResolved = true
    }
}

dependencies {
    // Provided by the ComiXed host application.
    add("provided", "org.comixedproject:comixed-plugins:5.0-SNAPSHOT")

    // Python runtime.
    implementation("org.python:jython-standalone:${property("jythonVersion")}")
    add("distributionRuntime", "org.python:jython-standalone:${property("jythonVersion")}")

    // Lombok.
    compileOnly("org.projectlombok:lombok:${property("lombokVersion")}")
    annotationProcessor("org.projectlombok:lombok:${property("lombokVersion")}")

    // Logging.
    implementation("org.apache.logging.log4j:log4j-api:${property("log4jVersion")}")
    implementation("org.apache.logging.log4j:log4j-core:${property("log4jVersion")}")

    // Tests.
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core:5.25.0")
    testImplementation("org.mockito:mockito-junit-jupiter:5.25.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

spotless {
    java {
        target("src/main/java/**/*.java", "src/test/java/**/*.java")
        googleJavaFormat("1.30.0")
    }
}

jacoco {
    toolVersion = "0.8.16"
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)

    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestReport)
}

sonar {
    properties {
        property("sonar.organization", "comixed")
        property("sonar.projectKey", "comixed_comixed-plugin-language-python")
        property("sonar.host.url", "https://sonarcloud.io")
        property(
            "sonar.links.scm",
            "https://github.com/comixed/comixed-plugin-language-python"
        )
        property(
            "sonar.links.issue",
            "https://github.com/comixed/comixed-plugin-language-python/issues"
        )
        property("sonar.sources", "src/main/java")
    }
}

val projectVersion = project.version.toString()

val gitLogOutput = providers.exec {
    workingDir(layout.projectDirectory)
    commandLine(
        "git",
        "log",
        "--date=format:%Y-%m-%d %H:%M:%S %z",
        "--format=%ad%x09%s%x09%an"
    )
    isIgnoreExitValue = true
}.standardOutput.asText

val generatePluginVersion = tasks.register("generatePluginVersion") {
    val outputDirectory = layout.buildDirectory.dir("generated/sources/pluginVersion/java")
    val pluginVersion = project.version.toString()

    inputs.property("pluginVersion", pluginVersion)
    outputs.dir(outputDirectory)

    doLast {
        val packageDirectory = outputDirectory.get()
            .dir("org/comixedproject/plugins/python")
            .asFile

        packageDirectory.mkdirs()

        packageDirectory.resolve("PluginVersion.java").writeText(
            """
            package org.comixedproject.plugins.python;

            /**
             * Provides the version of the Python language plugin.
             *
             * @author Darryl L. Pierce
             */
            public final class PluginVersion {
              public static final String VERSION = "$pluginVersion";

              private PluginVersion() {}
            }
            """.trimIndent() + "\n"
        )
    }
}

sourceSets {
    main {
        java.srcDir(generatePluginVersion)
    }
}

val generateChangelog = tasks.register("generateChangelog") {
    group = "build"
    description = "Generates the changelog from Git history."

    inputs.property("gitLog", gitLogOutput)
    outputs.file(layout.projectDirectory.file("CHANGELOG.md"))

    doLast {
        val entries = gitLogOutput.get()
            .lineSequence()
            .filter { it.isNotBlank() }
            .toList()

        val changelog = buildString {
            appendLine("# Changelog for the ComiXed Python Language Plugin v$projectVersion")
            appendLine()

            entries.forEach { entry ->
                val fields = entry.split('\t', limit = 3)

                if (fields.size == 3) {
                    val (date, subject, author) = fields

                    val formattedSubject = subject.replace(
                        Regex("""(?:Bug|UPDATE|FIX|ADD|NEW|#) ?#?(\d+)""")
                    ) { match ->
                        val issue = match.groupValues[1]
                        """[#$issue](https://github.com/comixed/comixed/issues/$issue)"""
                    }

                    appendLine("$date    $formattedSubject ($author)")
                }
            }
        }

        layout.projectDirectory.file("CHANGELOG.md")
            .asFile
            .writeText(changelog)
    }
}

val assemblyName = providers.gradleProperty("assemblyName").orElse("local")

tasks.register<Zip>("assembleDistribution") {
    dependsOn(tasks.jar, generateChangelog)

    val distributionDirectory = "comixed-plugin-language-python-$projectVersion"

    archiveBaseName.set("comixed-plugin-language-python")
    archiveVersion.set(projectVersion)
    archiveClassifier.set(assemblyName)
    destinationDirectory.set(layout.projectDirectory)

    into(distributionDirectory) {
        from(tasks.jar)

        // Bundle Jython, but not the ComiXed API or logging libraries.
        from(configurations["distributionRuntime"])

        from(
            "CHANGELOG.md",
            "CONTRIBUTORS.md",
            "INSTALLATION.md",
            "LICENSE",
            "README.md"
        )
    }
}
