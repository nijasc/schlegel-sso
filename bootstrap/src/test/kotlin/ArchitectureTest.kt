package dev.nilsschlegel.sso

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.verify.assertFalse
import kotlin.test.Test

private const val BASE = "dev.nilsschlegel.sso"
private val FRAMEWORKS = listOf("io.ktor.", "org.jetbrains.exposed.", "kotlinx.serialization.", "com.zaxxer.", "org.flywaydb.")
private val DATABASE = listOf("org.jetbrains.exposed.", "com.zaxxer.", "org.flywaydb.")
private const val DATABASE_FILE = "Database.kt"
private val ALLOWED =
    mapOf(
        "domain" to setOf("domain"),
        "app" to setOf("app", "domain"),
        "api" to setOf("api", "app", "domain"),
        "infrastructure" to setOf("infrastructure", "domain"),
    )

class ArchitectureTest {
    private val files = Konsist.scopeFromProduction().files

    @Test
    fun `each layer uses only the layers below it`() {
        files.filter { layerOf(it.packageName()) in ALLOWED }.assertFalse { file ->
            val allowed = ALLOWED[layerOf(file.packageName())].orEmpty()
            file.importNames().any { name -> layerOf(name.substringBeforeLast('.')).let { it != null && it !in allowed } }
        }
    }

    @Test
    fun `the domain and the use cases use no framework`() {
        files.filter { layerOf(it.packageName()) in setOf("domain", "app") }.assertFalse { file ->
            file.importNames().any { name -> FRAMEWORKS.any(name::startsWith) }
        }
    }

    @Test
    fun `routes never touch the database`() {
        files.filter { layerOf(it.packageName()) == "api" }.assertFalse { file ->
            file.importNames().any { name -> DATABASE.any(name::startsWith) }
        }
    }

    @Test
    fun `adapters use no serialization and no ktor outside the database setup`() {
        files.filter { layerOf(it.packageName()) == "infrastructure" }.assertFalse { file ->
            file.importNames().any { name ->
                name.startsWith("kotlinx.serialization.") || (name.startsWith("io.ktor.") && file.nameWithExtension != DATABASE_FILE)
            }
        }
    }

    @Test
    fun `features never use each other`() {
        files.assertFalse { file ->
            val own = featureOf(file.packageName())
            own != null && file.importNames().any { name -> featureOf(name.substringBeforeLast('.')).let { it != null && it != own } }
        }
    }
}

private fun KoFileDeclaration.packageName() = packagee?.name.orEmpty()

private fun KoFileDeclaration.importNames() = imports.map { it.name }

private fun layerOf(packageName: String): String? =
    when {
        packageName == BASE -> "bootstrap"
        packageName.startsWith("$BASE.") -> packageName.removePrefix("$BASE.").substringBefore('.').takeIf { it in ALLOWED } ?: "bootstrap"
        else -> null
    }

private fun featureOf(packageName: String): String? {
    if (layerOf(packageName) !in ALLOWED) return null
    return packageName.removePrefix("$BASE.").split('.').getOrNull(1)
}
