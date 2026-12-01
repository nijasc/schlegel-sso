package dev.nilsschlegel.sso

import io.github.nijasc.ktor.svelte.environment

private const val DEFAULT_PORT = 8080

data class Settings(
    val port: Int,
) {
    companion object {
        fun fromEnvironment(): Settings =
            environment(::env) {
                Settings(
                    port = int("PORT", "HTTP port", default = DEFAULT_PORT),
                )
            }
    }
}
