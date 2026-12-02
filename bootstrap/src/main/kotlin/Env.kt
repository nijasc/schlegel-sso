package dev.nilsschlegel.sso

import java.io.File

private val localEnv: Map<String, String> by lazy {
    generateSequence(File("").absoluteFile) { it.parentFile }
        .flatMap { sequenceOf(it.resolve(".env"), it.resolve("bootstrap/.env")) }
        .firstOrNull { it.isFile }
        ?.readLines()
        ?.filter { "=" in it && !it.trimStart().startsWith("#") }
        ?.associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
        ?.filterValues { it.isNotEmpty() }
        .orEmpty()
}

fun env(name: String): String? = System.getenv(name) ?: localEnv[name]
