package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.api.ProfileSessions
import dev.nilsschlegel.sso.api.RelyingParties
import dev.nilsschlegel.sso.api.access.OAUTH_RATE_LIMIT
import dev.nilsschlegel.sso.api.access.accessRoutes
import dev.nilsschlegel.sso.api.access.oidcRoutes
import dev.nilsschlegel.sso.api.configureErrors
import dev.nilsschlegel.sso.api.profile.SIGN_IN_RATE_LIMIT
import dev.nilsschlegel.sso.api.profile.profileRoutes
import dev.nilsschlegel.sso.api.profileSessions
import dev.nilsschlegel.sso.api.refreshProfileSessions
import dev.nilsschlegel.sso.infrastructure.connectDatabase
import dev.nilsschlegel.sso.infrastructure.profile.S3AvatarStore
import io.github.nijasc.ktor.svelte.Svelte
import io.github.nijasc.ktor.svelte.startupStep
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.routing.routing
import kotlin.time.Duration.Companion.minutes

fun main() {
    val settings = Settings.fromEnvironment()
    embeddedServer(Netty, port = settings.port) { module(settings) }.start(wait = true)
}

fun Application.module(settings: Settings) {
    val storage = S3AvatarStore(settings.storage)
    if (!generatesTypeScriptOnly()) {
        val dataSource =
            startupStep("database") {
                connectDatabase(settings.database.url, settings.database.user, settings.database.password)
            }
        monitor.subscribe(ApplicationStopped) { dataSource.close() }
        startupStep("storage") { storage.ensureBucket() }
    }
    app(Wiring.exposed(storage), secureCookies = settings.secureCookies, publicUrl = settings.publicUrl)
}

private fun generatesTypeScriptOnly(): Boolean =
    System.getProperty("ktor.svelte.generateTsOnly") == "true" || System.getProperty("ktor.svelte.generateTsVerify") != null

fun Application.app(
    wiring: Wiring,
    secureCookies: Boolean = true,
    publicUrl: String? = null,
) {
    val sessions = ProfileSessions(wiring.resolveSession, wiring.refreshSession, wiring.endSession, secureCookies)
    val relyingParties = RelyingParties(publicUrl)

    install(Svelte) {
        generateTs = true
        healthEndpoint = true
        profileSessions(sessions)
        rateLimit {
            limit(SIGN_IN_RATE_LIMIT, requests = 10, per = 1.minutes)
            limit(OAUTH_RATE_LIMIT, requests = 120, per = 1.minutes)
        }
        transport {
            json()
            compression()
        }
    }
    configureErrors()
    refreshProfileSessions(sessions)

    routing {
        profileRoutes(sessions, relyingParties, wiring.profile)
        accessRoutes(sessions, relyingParties, wiring.access)
        oidcRoutes(sessions, relyingParties, wiring.oidc)
    }
}
