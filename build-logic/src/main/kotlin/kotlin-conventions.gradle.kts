import org.jetbrains.gradle.ext.packagePrefix
import org.jetbrains.gradle.ext.settings

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jlleitschuh.gradle.ktlint")
    idea
    id("org.jetbrains.gradle.plugin.idea-ext")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

kotlin {
    compilerOptions {
        optIn.add("kotlin.uuid.ExperimentalUuidApi")
    }
}

dependencies {
    "testImplementation"(platform(libs.findLibrary("junit-bom").get()))
    "testImplementation"(libs.findLibrary("kotlin-test-junit5").get())
    "testRuntimeOnly"(libs.findLibrary("junit-platform-launcher").get())
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

ktlint {
    filter {
        exclude { it.file.invariantSeparatorsPath.contains("/build/") }
    }
}

val basePackage = "dev.nilsschlegel.sso"
val modulePackage =
    when {
        path == ":bootstrap" -> basePackage
        else -> "$basePackage.${project.name}"
    }

idea {
    module {
        settings {
            packagePrefix["src/main/kotlin"] = modulePackage
            packagePrefix["src/test/kotlin"] = modulePackage
        }
    }
}
