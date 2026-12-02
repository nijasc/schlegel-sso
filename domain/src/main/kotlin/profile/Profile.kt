package dev.nilsschlegel.sso.domain.profile

import kotlin.time.Instant
import kotlin.uuid.Uuid

@JvmInline
value class ProfileId(val value: Uuid)

data class Profile(
    val id: ProfileId,
    val name: String,
    val avatarUrl: String?,
    val email: String,
    val permissions: List<Permission>,
    val passwordHash: String?,
    val administrator: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant
) {
    init {
        require(name.length >= MIN_NAME_LENGTH) {"Name must be at least $MIN_NAME_LENGTH characters"}
    }

    companion object {
        const val MAX_NAME_LENGTH = 64
        const val MIN_NAME_LENGTH = 3
        const val MAX_EMAIL_LENGTH = 256
    }
}

data class ProfileRequest(
    val name: String,
    val avatarUrl: String?,
    val email: String,
    val password: String
)

enum class Permission {
    CREATE_PROFILE,
    EDIT_PROFILES
}
