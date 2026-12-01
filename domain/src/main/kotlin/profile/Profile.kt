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
    val groups: List<GroupId>,
    val createdAt: Instant,
    val updatedAt: Instant
) {
    companion object {
        const val MAX_NAME_LENGTH = 64
        const val MIN_NAME_LENGTH = 3
        const val MAX_EMAIL_LENGTH = 256
    }
}

@JvmInline
value class GroupId(val value: Uuid)

data class Group(
    val id: GroupId,
    val name: String,
    val color: String,
    val icon: String,
    val description: String,
    val permissions: List<Permission>,
    val createdAt: Instant,
    val updatedAt: Instant
)

enum class Permission {
    CREATE_PROFILE,
    EDIT_PROFILES
}
