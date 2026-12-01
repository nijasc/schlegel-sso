package dev.nilsschlegel.sso.api

import dev.nilsschlegel.sso.domain.DomainException
import io.github.nijasc.ktor.svelte.ValidationException
import io.ktor.http.*
import io.ktor.http.content.*
import io.ktor.server.application.*
import io.ktor.server.plugins.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import kotlinx.serialization.Serializable

@Serializable
data class Problem(
    val message: String,
)

class ApiException(
    val status: HttpStatusCode,
    override val message: String,
) : RuntimeException(message)

fun Application.configureErrors() {
    install(StatusPages) {
        exception<DomainException> { call, cause ->
            call.respond(cause.status(), Problem(cause.message))
        }
        exception<ApiException> { call, cause ->
            call.respond(cause.status, Problem(cause.message))
        }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, Problem("The request is not valid."))
        }
        exception<NotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, Problem("That does not exist."))
        }
        exception<Exception> { call, cause ->
            if (cause is ValidationException) throw cause
            call.application.log.error("Request failed", cause)
            call.respond(HttpStatusCode.InternalServerError, Problem("Something went wrong."))
        }
        status(HttpStatusCode.NotFound) { status ->
            if (content is OutgoingContent.NoContent && call.request.path().startsWith("/api/")) {
                call.respond(status, Problem("That does not exist."))
            }
        }
    }
}

private fun DomainException.status(): HttpStatusCode =
    when (this) {
        is DomainException.Invalid -> HttpStatusCode.UnprocessableEntity
        is DomainException.NotFound -> HttpStatusCode.NotFound
        is DomainException.Conflict -> HttpStatusCode.Conflict
        is DomainException.Forbidden -> HttpStatusCode.Forbidden
    }
