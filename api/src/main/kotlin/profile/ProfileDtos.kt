package dev.nilsschlegel.sso.api.profile

import dev.nilsschlegel.sso.api.avatarUrl
import dev.nilsschlegel.sso.app.profile.UserOverview
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.profile.Passkey
import io.github.nijasc.ktor.svelte.Rule
import io.github.nijasc.ktor.svelte.Sensitive
import io.ktor.openapi.JsonSchema
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlin.time.Instant
import kotlin.uuid.Uuid

@Serializable
data class ProfilePreview(
    val id: Uuid,
    val name: String,
    val avatarUrl: String?,
    val admin: Boolean,
)

fun Profile.toPreview() = ProfilePreview(id.value, name, avatarUrl(), administrator)

@Serializable
data class OwnerRequest(
    @JsonSchema.MinLength(Profile.MIN_NAME_LENGTH) @JsonSchema.MaxLength(Profile.MAX_NAME_LENGTH) val name: String,
    @Rule.Email val email: String,
    @Sensitive @Rule.StrongPassword val password: String,
)

@Serializable
data class SignInMethodsAnswer(
    val password: Boolean,
    val passkey: Boolean,
)

@Serializable
data class PasswordSignIn(
    @Sensitive val password: String,
)

@Serializable
data class NameChange(
    @JsonSchema.MinLength(Profile.MIN_NAME_LENGTH) @JsonSchema.MaxLength(Profile.MAX_NAME_LENGTH) val name: String,
)

@Serializable
data class PasswordChange(
    @Sensitive val currentPassword: String,
    @Sensitive @Rule.StrongPassword val newPassword: String,
)

@Serializable
data class AvatarUpload(
    val data: String,
)

@Serializable
data class PasskeyInfo(
    val credentialId: String,
    val createdAt: Instant,
)

fun Passkey.toInfo() = PasskeyInfo(credentialId, createdAt)

@Serializable
data class UserSummary(
    val id: Uuid,
    val name: String,
    val email: String,
    val avatarUrl: String?,
    val admin: Boolean,
    val setupComplete: Boolean,
    val passkeys: Int,
)

fun UserOverview.toSummary() =
    UserSummary(profile.id.value, profile.name, profile.email, profile.avatarUrl(), profile.administrator, profile.setupComplete, passkeys)

fun Profile.toSummary(passkeys: Int) = UserOverview(this, passkeys).toSummary()

@Serializable
data class UserRequest(
    @JsonSchema.MinLength(Profile.MIN_NAME_LENGTH) @JsonSchema.MaxLength(Profile.MAX_NAME_LENGTH) val name: String,
    @Rule.Email val email: String,
    val admin: Boolean,
)

@Serializable
data class IssuedPasswordAnswer(
    val user: UserSummary,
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
