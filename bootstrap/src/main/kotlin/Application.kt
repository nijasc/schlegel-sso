package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.api.configureErrors
import dev.nilsschlegel.sso.api.profile.ProfileSessions
import dev.nilsschlegel.sso.api.profile.RelyingParties
import dev.nilsschlegel.sso.api.profile.SIGN_IN_RATE_LIMIT
import dev.nilsschlegel.sso.api.profile.authRoutes
import dev.nilsschlegel.sso.api.profile.profileRoutes
import dev.nilsschlegel.sso.api.profile.profileSessions
import dev.nilsschlegel.sso.api.profile.refreshProfileSessions
import dev.nilsschlegel.sso.infrastructure.connectDatabase
import io.github.nijasc.ktor.svelte.Svelte
import io.github.nijasc.ktor.svelte.startupStep
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.routing.*
import kotlin.time.Duration.Companion.minutes

fun main() {
    val settings = Settings.fromEnvironment()
    embeddedServer(Netty, port = settings.port) { module(settings) }.start(wait = true)
}

fun Application.module(settings: Settings) {
    if (!generatesTypeScriptOnly()) {
        val dataSource =
            startupStep("database") {
                connectDatabase(settings.database.url, settings.database.user, settings.database.password)
            }
        monitor.subscribe(ApplicationStopped) { dataSource.close() }
    }
    app(Wiring.exposed(), secureCookies = settings.secureCookies, publicUrl = settings.publicUrl)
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
        }
        transport {
            json()
            compression()
        }
    }
    configureErrors()
    refreshProfileSessions(sessions)

    routing {
        profileRoutes(wiring.getAllProfiles, wiring.getProfileById, wiring.createProfile)
        authRoutes(sessions, relyingParties, wiring.auth)
    }
}
