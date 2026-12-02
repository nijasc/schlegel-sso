package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.api.configureErrors
import dev.nilsschlegel.sso.api.profile.profileRoutes
import dev.nilsschlegel.sso.infrastructure.connectDatabase
import io.github.nijasc.ktor.svelte.Svelte
import io.github.nijasc.ktor.svelte.startupStep
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.routing.*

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
    app(Wiring.exposed())
}

private fun generatesTypeScriptOnly(): Boolean =
    System.getProperty("ktor.svelte.generateTsOnly") == "true" || System.getProperty("ktor.svelte.generateTsVerify") != null

fun Application.app(wiring: Wiring) {
    install(Svelte) {
        generateTs = true
        healthEndpoint = true
        transport {
            json()
            compression()
        }
    }
    configureErrors()

    routing {
        profileRoutes(wiring.getAllProfiles, wiring.getProfileById, wiring.createProfile)
    }
}
