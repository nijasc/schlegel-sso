package dev.nilsschlegel.sso.api.profile

import com.sun.tools.javac.code.Preview
import dev.nilsschlegel.sso.app.profile.CreateProfile
import dev.nilsschlegel.sso.app.profile.GetAllProfiles
import dev.nilsschlegel.sso.app.profile.GetProfileById
import dev.nilsschlegel.sso.domain.profile.Profile
import io.github.nijasc.ktor.svelte.Rule
import io.github.nijasc.ktor.svelte.pathParameter
import io.ktor.http.HttpStatusCode
import io.ktor.openapi.JsonSchema
import io.ktor.server.request.host
import io.ktor.server.request.receive
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.security.SecureRandom
import java.util.Base64
import kotlin.uuid.Uuid

private val secureRandom = SecureRandom()

private fun randomChallenge(): String {
    val bytes = ByteArray(32).also(secureRandom::nextBytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

fun Route.profileRoutes(getAllProfiles: GetAllProfiles, getProfileById: GetProfileById, createProfile: CreateProfile) {
    route("/api/profiles") {
        get {
            call.respond(getAllProfiles().map { it.toPreview() })
        }
        post {
            val preview = call.receive<ProfileRequest>()
            val new = createProfile(preview.toRequest())
            call.respond(HttpStatusCode.Created, new.toPreview())
        }
        route("/{id}") {
            get {
                val id = call.pathParameter<Uuid>("id")
                call.respond(getProfileById(id).toPreview())
            }
            route("/auth/passkey/login") {
                get("/options") {
                    call.respond(
                        PasskeyOptions(
                            challenge = randomChallenge(),
                            rpId = call.request.host(),
                            timeout = 60_000,
                            userVerification = "preferred",
                            allowCredentials = emptyList()
                        )
                    )
                }
                post("/verify") {
                    val payload = call.receive<PasskeyVerification>()
                    call.application.environment.log.info("Passkey verify: ${payload.id}")
                    call.respond(PasskeyVerifyResult(verified = true))
                }
            }
        }
    }
}

@Serializable
data class PasskeyOptions(
    val challenge: String,
    val rpId: String,
    val timeout: Int,
    val userVerification: String,
    val allowCredentials: List<String>
)

@Serializable
data class PasskeyVerification(
    val id: String,
    val rawId: String,
    val type: String,
    val response: PasskeyVerificationResponse,
    val clientExtensionResults: JsonObject = JsonObject(emptyMap()),
    val authenticatorAttachment: String? = null
)

@Serializable
data class PasskeyVerificationResponse(
    val clientDataJSON: String,
    val authenticatorData: String,
    val signature: String,
    val userHandle: String? = null
)

@Serializable
data class PasskeyVerifyResult(
    val verified: Boolean
)

@Serializable
data class ProfilePreview(
    val id: Uuid, val name: String, val avatarUrl: String?, val admin: Boolean
)

@Serializable
data class ProfileRequest(
    @JsonSchema.MinLength(Profile.MIN_NAME_LENGTH) @JsonSchema.MaxLength(Profile.MAX_NAME_LENGTH) val name: String,
    @Rule.Email val email: String,
    @Rule.WebAddress val avatarUrl: String?,
    @Rule.StrongPassword val password: String
)
