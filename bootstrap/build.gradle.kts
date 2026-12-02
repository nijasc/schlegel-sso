import io.github.nijasc.ktor.svelte.gradle.DaisyTheme
import io.github.nijasc.ktor.svelte.gradle.PackageManager
import io.github.nijasc.ktor.svelte.gradle.tasks.SvelteGenerateMigrationsTask

plugins {
    id("kotlin-conventions")
    id("io.ktor.plugin")
    application
    id("io.github.nijasc.ktor-svelte")
}

group = "dev.nilsschlegel.sso"
version = rootProject.file("version.txt").readText().trim()

application {
    mainClass = "dev.nilsschlegel.sso.ApplicationKt"
}

ktor {
    openApi {
        enabled = true
        codeInferenceEnabled = true
        onlyCommented = false
    }
    fatJar {
        archiveFileName = "schlegel-sso-all.jar"
    }
}

tasks.named<JavaExec>("run") {
    workingDir = rootDir
}

svelte {
    frontendDir = layout.projectDirectory.dir("../frontend")
    agentsGuide = false
    packageManager = PackageManager.Bun
    bunVersion = "1.4.5"
    dev {
        openBrowser = false
    }
    utils {
        flyway()
    }
    libraries {
        tailwind {
            typography()
        }
        daisyUi {
            themes(DaisyTheme.ShadcnLight, DaisyTheme.ShadcnDark)
            defaultTheme(DaisyTheme.ShadcnLight)
            prefersDark(DaisyTheme.ShadcnDark)
        }
        lucide {
            allIcons()
        }
        components()
        routes()
        toasts()
    }
}

tasks.withType<SvelteGenerateMigrationsTask>().configureEach {
    tableClasses.from(project(":infrastructure").layout.buildDirectory.dir("classes/kotlin/main"))
}

dependencies {
    implementation(projects.api)
    implementation(projects.infrastructure)
    implementation(libs.ktor.server.netty)
    implementation(libs.logback)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.konsist)
}
