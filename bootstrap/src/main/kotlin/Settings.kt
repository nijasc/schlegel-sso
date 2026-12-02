package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.infrastructure.profile.S3Settings
import io.github.nijasc.ktor.svelte.environment

private const val DEFAULT_PORT = 8080

data class Settings(
    val port: Int,
    val database: DatabaseSettings,
    val storage: S3Settings,
    val secureCookies: Boolean,
    val publicUrl: String?,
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
                    storage =
                        S3Settings(
                            endpoint =
                                string(
                                    "S3_ENDPOINT",
                                    "Address of the S3 compatible storage for avatars",
                                    example = "http://localhost:9000",
                                ),
                            bucket = string("S3_BUCKET", "Bucket that holds the avatars", default = "avatars"),
                            region = string("S3_REGION", "Region of the bucket", default = "auto"),
                            accessKeyId = string("S3_ACCESS_KEY_ID", "Access key of the storage", example = "schlegel-sso"),
                            secretAccessKey = secret("S3_SECRET_ACCESS_KEY", "Secret key of the storage"),
                        ),
                    secureCookies =
                        boolean(
                            "SECURE_COOKIES",
                            "Send the session cookie over HTTPS only. Turn off only for local development over plain HTTP.",
                            default = true,
                        ),
                    publicUrl =
                        optional(
                            "PUBLIC_URL",
                            "Address users open the app at. Passkeys and the OIDC issuer use it. Without it the requested host is used.",
                            example = "https://sso.nilsschlegel.dev",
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
