package dev.nilsschlegel.sso.api.profile

import dev.nilsschlegel.sso.domain.profile.Profile
import dev.nilsschlegel.sso.domain.profile.SignInMethod
import io.github.nijasc.ktor.svelte.Sensitive
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlin.uuid.Uuid

@Serializable
data class CurrentProfile(
    val id: Uuid,
    val name: String,
    val email: String,
    val avatarUrl: String?,
    val admin: Boolean,
)

fun Profile.toCurrent() = CurrentProfile(id.value, name, email, avatarUrl, administrator)

@Serializable
data class SignInMethodAnswer(
    val method: SignInMethod,
)

@Serializable
data class PasswordSignIn(
    @Sensitive val password: String,
)

@Serializable
data class PasskeyOptions(
    val challenge: String,
    val rpId: String,
    val timeout: Int,
    val userVerification: String,
    val allowCredentials: List<String>,
)

@Serializable
data class PasskeyVerification(
    val id: String,
    val rawId: String,
    val type: String,
    val response: PasskeyVerificationResponse,
    val clientExtensionResults: JsonObject = JsonObject(emptyMap()),
    val authenticatorAttachment: String? = null,
)

@Serializable
data class PasskeyVerificationResponse(
    val clientDataJSON: String,
    val authenticatorData: String,
    val signature: String,
    val userHandle: String? = null,
)

@Serializable
data class PasskeyRegistrationOptions(
    val challenge: String,
    val rpId: String,
    val rpName: String,
    val userId: String,
    val userName: String,
    val userDisplayName: String,
    val algorithms: List<Int>,
    val timeout: Int,
    val excludeCredentials: List<String>,
)

@Serializable
data class PasskeyRegistration(
    val id: String,
    val rawId: String,
    val type: String,
    val response: PasskeyAttestationResponse,
)

@Serializable
data class PasskeyAttestationResponse(
    val clientDataJSON: String,
    val attestationObject: String,
)

@Serializable
data class PasskeyRegistered(
    val credentialId: String,
)
