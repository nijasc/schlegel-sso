package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.api.configureErrors
import dev.nilsschlegel.sso.api.profile.profileRoutes
import io.github.nijasc.ktor.svelte.Svelte
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.routing.*

fun main() {
    val settings = Settings.fromEnvironment()
    embeddedServer(Netty, port = settings.port) { module(settings) }.start(wait = true)
}

fun Application.module(settings: Settings) {
    app(Wiring.inMemory())
}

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
        profileRoutes(wiring.getAllProfiles, wiring.getProfileById)
    }
}
