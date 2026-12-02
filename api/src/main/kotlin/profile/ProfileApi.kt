package dev.nilsschlegel.sso.api.profile

import dev.nilsschlegel.sso.api.ApiException
import dev.nilsschlegel.sso.api.ProfileSessions
import dev.nilsschlegel.sso.api.RelyingParties
import dev.nilsschlegel.sso.api.toCurrent
import dev.nilsschlegel.sso.app.profile.ChangePassword
import dev.nilsschlegel.sso.app.profile.CompleteSetup
import dev.nilsschlegel.sso.app.profile.CreateOwner
import dev.nilsschlegel.sso.app.profile.CreateUser
import dev.nilsschlegel.sso.app.profile.DeleteUser
import dev.nilsschlegel.sso.app.profile.FinishPasskeyRegistration
import dev.nilsschlegel.sso.app.profile.FinishPasskeySignIn
import dev.nilsschlegel.sso.app.profile.GetAvatar
import dev.nilsschlegel.sso.app.profile.GetProfile
import dev.nilsschlegel.sso.app.profile.GetSignInMethods
import dev.nilsschlegel.sso.app.profile.ListPasskeys
import dev.nilsschlegel.sso.app.profile.ListProfiles
import dev.nilsschlegel.sso.app.profile.ListUsers
import dev.nilsschlegel.sso.app.profile.RemoveAvatar
import dev.nilsschlegel.sso.app.profile.RemovePasskey
import dev.nilsschlegel.sso.app.profile.RenameProfile
import dev.nilsschlegel.sso.app.profile.ResetUser
import dev.nilsschlegel.sso.app.profile.SetAvatar
import dev.nilsschlegel.sso.app.profile.SignInWithPassword
import dev.nilsschlegel.sso.app.profile.StartPasskeyRegistration
import dev.nilsschlegel.sso.app.profile.StartPasskeySignIn
import dev.nilsschlegel.sso.app.profile.StartSession
import dev.nilsschlegel.sso.app.profile.UpdateUser
import dev.nilsschlegel.sso.domain.profile.PasskeyAssertion
import io.github.nijasc.ktor.svelte.pathParameter
import io.ktor.http.CacheControl
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.receive
import io.ktor.server.response.cacheControl
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64
import kotlin.uuid.Uuid

const val SIGN_IN_RATE_LIMIT = "sign-in"

private const val PASSKEY_TIMEOUT_MILLIS = 60_000
private const val RELYING_PARTY_NAME = "Schlegel SSO"
private const val AVATAR_MAX_AGE_SECONDS = 31_536_000
private val PASSKEY_ALGORITHMS = listOf(-7, -8, -257)

private val base64Url = Base64.getUrlEncoder().withoutPadding()

private fun ByteArray.toBase64Url(): String = base64Url.encodeToString(this)

private fun String.fromBase64Url(field: String): ByteArray =
    runCatching { Base64.getUrlDecoder().decode(this) }.getOrNull()
        ?: throw ApiException(HttpStatusCode.BadRequest, "$field is not base64url.")

private fun String.fromBase64(field: String): ByteArray =
    runCatching { Base64.getDecoder().decode(substringAfter("base64,")) }.getOrNull()
        ?: throw ApiException(HttpStatusCode.BadRequest, "$field is not base64.")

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

class ProfileFeature(
    val listProfiles: ListProfiles,
    val getProfile: GetProfile,
    val getAvatar: GetAvatar,
    val createOwner: CreateOwner,
    val startSession: StartSession,
    val getSignInMethods: GetSignInMethods,
    val signInWithPassword: SignInWithPassword,
    val startPasskeySignIn: StartPasskeySignIn,
    val finishPasskeySignIn: FinishPasskeySignIn,
    val startPasskeyRegistration: StartPasskeyRegistration,
    val finishPasskeyRegistration: FinishPasskeyRegistration,
    val listPasskeys: ListPasskeys,
    val removePasskey: RemovePasskey,
    val completeSetup: CompleteSetup,
    val renameProfile: RenameProfile,
    val changePassword: ChangePassword,
    val setAvatar: SetAvatar,
    val removeAvatar: RemoveAvatar,
    val listUsers: ListUsers,
    val createUser: CreateUser,
    val updateUser: UpdateUser,
    val resetUser: ResetUser,
    val deleteUser: DeleteUser,
)

fun Route.profileRoutes(
    sessions: ProfileSessions,
    relyingParties: RelyingParties,
    feature: ProfileFeature,
) {
    route("/api/profiles") {
        get { call.respond(feature.listProfiles().map { it.toPreview() }) }
        post {
            val body = call.receive<OwnerRequest>()
            val owner = feature.createOwner(body.name, body.email, body.password)
            sessions.start(call, feature.startSession(owner).token)
            call.respond(HttpStatusCode.Created, owner.toCurrent())
        }
        route("/{id}") {
            get { call.respond(feature.getProfile(call.pathParameter<Uuid>("id")).toPreview()) }
            get("/avatar") {
                val avatar = feature.getAvatar(call.pathParameter<Uuid>("id"))
                call.response.cacheControl(CacheControl.MaxAge(AVATAR_MAX_AGE_SECONDS, visibility = CacheControl.Visibility.Public))
                call.response.header("X-Content-Type-Options", "nosniff")
                call.response.header("Content-Security-Policy", "default-src 'none'")
                call.respondBytes(avatar.bytes, ContentType.parse(avatar.contentType))
            }
            route("/auth") {
                get("/method") {
                    val methods = feature.getSignInMethods(call.pathParameter<Uuid>("id"))
                    call.respond(SignInMethodsAnswer(methods.password, methods.passkey))
                }
                rateLimit(RateLimitName(SIGN_IN_RATE_LIMIT)) {
                    post("/password") {
                        val body = call.receive<PasswordSignIn>()
                        val started = feature.signInWithPassword(call.pathParameter<Uuid>("id"), body.password)
                        sessions.start(call, started.token)
                        call.respond(started.profile.toCurrent())
                    }
                    get("/passkey/login/options") {
                        val options = feature.startPasskeySignIn(call.pathParameter<Uuid>("id"))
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
                    post("/passkey/login/verify") {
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
                            feature.finishPasskeySignIn(
                                call.pathParameter<Uuid>("id"),
                                relyingParties.of(call),
                                signedChallenge(assertion.clientDataJSON),
                                assertion,
                            )
                        sessions.start(call, started.token)
                        call.respond(started.profile.toCurrent())
                    }
                }
            }
        }
    }
    route("/api/session") {
        delete {
            sessions.end(call)
            call.respond(HttpStatusCode.NoContent)
        }
    }
    route("/api/me") {
        put("/name") {
            val body = call.receive<NameChange>()
            call.respond(feature.renameProfile(sessions.profile(call), body.name).toCurrent())
        }
        post("/setup") {
            val body = call.receive<NameChange>()
            call.respond(feature.completeSetup(sessions.profile(call), body.name).toCurrent())
        }
        put("/password") {
            val body = call.receive<PasswordChange>()
            call.respond(feature.changePassword(sessions.profile(call), body.currentPassword, body.newPassword).toCurrent())
        }
        put("/avatar") {
            val body = call.receive<AvatarUpload>()
            call.respond(feature.setAvatar(sessions.profile(call), body.data.fromBase64("data")).toCurrent())
        }
        delete("/avatar") { call.respond(feature.removeAvatar(sessions.profile(call)).toCurrent()) }
        route("/passkeys") {
            get { call.respond(feature.listPasskeys(sessions.profile(call)).map { it.toInfo() }) }
            post("/options") {
                val profile = sessions.profile(call)
                val options = feature.startPasskeyRegistration(profile)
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
                val profile = sessions.profile(call)
                val body = call.receive<PasskeyRegistration>()
                val clientDataJSON = body.response.clientDataJSON.fromBase64Url("clientDataJSON")
                val passkey =
                    feature.finishPasskeyRegistration(
                        profile,
                        relyingParties.of(call),
                        signedChallenge(clientDataJSON),
                        clientDataJSON,
                        body.response.attestationObject.fromBase64Url("attestationObject"),
                    )
                call.respond(HttpStatusCode.Created, passkey.toInfo())
            }
            delete("/{credentialId}") {
                feature.removePasskey(sessions.profile(call), call.pathParameter<String>("credentialId"))
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
    route("/api/admin/users") {
        get { call.respond(feature.listUsers(sessions.admin(call)).map { it.toSummary() }) }
        post {
            val body = call.receive<UserRequest>()
            val issued = feature.createUser(sessions.admin(call), body.name, body.email, body.admin)
            call.respond(HttpStatusCode.Created, IssuedPasswordAnswer(issued.profile.toSummary(0), issued.password))
        }
        route("/{id}") {
            put {
                val body = call.receive<UserRequest>()
                val updated = feature.updateUser(sessions.admin(call), call.pathParameter<Uuid>("id"), body.name, body.email, body.admin)
                call.respond(feature.listUsers(sessions.admin(call)).first { it.profile.id == updated.id }.toSummary())
            }
            post("/reset") {
                val issued = feature.resetUser(sessions.admin(call), call.pathParameter<Uuid>("id"))
                call.respond(IssuedPasswordAnswer(issued.profile.toSummary(0), issued.password))
            }
            delete {
                feature.deleteUser(sessions.admin(call), call.pathParameter<Uuid>("id"))
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
