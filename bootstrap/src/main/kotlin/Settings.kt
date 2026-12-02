package dev.nilsschlegel.sso

import io.github.nijasc.ktor.svelte.environment

private const val DEFAULT_PORT = 8080

data class Settings(
    val port: Int,
    val database: DatabaseSettings,
) {
    companion object {
        fun fromEnvironment(): Settings =
            environment(::env) {
                Settings(
                    port = int("PORT", "HTTP port", default = DEFAULT_PORT),
                    database =
                        DatabaseSettings(
                            url =
                                string(
                                    "DATABASE_URL",
                                    "JDBC URL of the PostgreSQL database",
                                    example = "jdbc:postgresql://localhost:5432/schlegel_sso",
                                ),
                            user = string("DATABASE_USER", "PostgreSQL user", example = "schlegel_sso"),
                            password = secret("DATABASE_PASSWORD", "Password of the PostgreSQL user"),
                        ),
                )
            }
    }
}

data class DatabaseSettings(
    val url: String,
    val user: String,
    val password: String,
)
