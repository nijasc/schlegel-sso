package dev.nilsschlegel.sso.api.profile

import dev.nilsschlegel.sso.api.ApiException
import dev.nilsschlegel.sso.app.profile.FinishPasskeyRegistration
import dev.nilsschlegel.sso.app.profile.FinishPasskeySignIn
import dev.nilsschlegel.sso.app.profile.GetSignInMethod
import dev.nilsschlegel.sso.app.profile.SignInWithPassword
import dev.nilsschlegel.sso.app.profile.StartPasskeyRegistration
import dev.nilsschlegel.sso.app.profile.StartPasskeySignIn
import dev.nilsschlegel.sso.domain.profile.PasskeyAssertion
import io.github.nijasc.ktor.svelte.pathParameter
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64
import kotlin.uuid.Uuid

const val SIGN_IN_RATE_LIMIT = "sign-in"

private const val PASSKEY_TIMEOUT_MILLIS = 60_000
private const val RELYING_PARTY_NAME = "Schlegel SSO"

private val PASSKEY_ALGORITHMS = listOf(-7, -8, -257)

private val base64Url = Base64.getUrlEncoder().withoutPadding()

private fun ByteArray.toBase64Url(): String = base64Url.encodeToString(this)

private val clientDataFormat = Json { ignoreUnknownKeys = true }

@Serializable
private class ClientData(
    val challenge: String,
)

private fun signedChallenge(clientDataJSON: ByteArray): ByteArray =
    runCatching { clientDataFormat.decodeFromString<ClientData>(clientDataJSON.decodeToString()) }
        .getOrNull()
        ?.challenge
        ?.fromBase64Url("challenge")
        ?: throw ApiException(HttpStatusCode.BadRequest, "clientDataJSON has no challenge.")

private fun String.fromBase64Url(field: String): ByteArray =
    runCatching { Base64.getUrlDecoder().decode(this) }.getOrNull()
        ?: throw ApiException(HttpStatusCode.BadRequest, "$field is not base64url.")

class AuthUseCases(
    val getSignInMethod: GetSignInMethod,
    val signInWithPassword: SignInWithPassword,
    val startPasskeySignIn: StartPasskeySignIn,
    val finishPasskeySignIn: FinishPasskeySignIn,
    val startPasskeyRegistration: StartPasskeyRegistration,
    val finishPasskeyRegistration: FinishPasskeyRegistration,
)

fun Route.authRoutes(
    sessions: ProfileSessions,
    relyingParties: RelyingParties,
    auth: AuthUseCases,
) {
    route("/api/profiles/{id}/auth") {
        get("/method") {
            val id = call.pathParameter<Uuid>("id")
            call.respond(SignInMethodAnswer(auth.getSignInMethod(id)))
        }
        rateLimit(RateLimitName(SIGN_IN_RATE_LIMIT)) {
            post("/password") {
                val id = call.pathParameter<Uuid>("id")
                val body = call.receive<PasswordSignIn>()
                val started = auth.signInWithPassword(id, body.password)
                sessions.start(call, started.token)
                call.respond(started.profile.toCurrent())
            }
            route("/passkey/login") {
                get("/options") {
                    val id = call.pathParameter<Uuid>("id")
                    val options = auth.startPasskeySignIn(id)
                    call.respond(
                        PasskeyOptions(
                            challenge = options.challenge.toBase64Url(),
                            rpId = relyingParties.of(call).id,
                            timeout = PASSKEY_TIMEOUT_MILLIS,
                            userVerification = "required",
                            allowCredentials = options.allowCredentialIds,
                        ),
                    )
                }
                post("/verify") {
                    val id = call.pathParameter<Uuid>("id")
                    val body = call.receive<PasskeyVerification>()
                    val assertion =
                        PasskeyAssertion(
                            credentialId = body.rawId,
                            clientDataJSON = body.response.clientDataJSON.fromBase64Url("clientDataJSON"),
                            authenticatorData = body.response.authenticatorData.fromBase64Url("authenticatorData"),
                            signature = body.response.signature.fromBase64Url("signature"),
                            userHandle = body.response.userHandle?.fromBase64Url("userHandle"),
                        )
                    val started =
                        auth.finishPasskeySignIn(id, relyingParties.of(call), signedChallenge(assertion.clientDataJSON), assertion)
                    sessions.start(call, started.token)
                    call.respond(started.profile.toCurrent())
                }
            }
        }
    }
    route("/api/session") {
        delete {
            sessions.end(call)
            call.respond(HttpStatusCode.NoContent)
        }
        route("/passkeys") {
            post("/options") {
                val profile = sessions.require(call).profile
                val options = auth.startPasskeyRegistration(profile)
                val relyingParty = relyingParties.of(call)
                call.respond(
                    PasskeyRegistrationOptions(
                        challenge = options.challenge.toBase64Url(),
                        rpId = relyingParty.id,
                        rpName = RELYING_PARTY_NAME,
                        userId = options.userId.toBase64Url(),
                        userName = options.userName,
                        userDisplayName = options.userDisplayName,
                        algorithms = PASSKEY_ALGORITHMS,
                        timeout = PASSKEY_TIMEOUT_MILLIS,
                        excludeCredentials = options.excludeCredentialIds,
                    ),
                )
            }
            post {
                val profile = sessions.require(call).profile
                val body = call.receive<PasskeyRegistration>()
                val clientDataJSON = body.response.clientDataJSON.fromBase64Url("clientDataJSON")
                val passkey =
                    auth.finishPasskeyRegistration(
                        profile,
                        relyingParties.of(call),
                        signedChallenge(clientDataJSON),
                        clientDataJSON,
                        body.response.attestationObject.fromBase64Url("attestationObject"),
                    )
                call.respond(HttpStatusCode.Created, PasskeyRegistered(passkey.credentialId))
            }
        }
    }
}
