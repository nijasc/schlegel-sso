package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.api.configureErrors
import io.github.nijasc.ktor.svelte.Svelte
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.routing.routing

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
    }
}
