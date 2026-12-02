package dev.nilsschlegel.sso.domain.access

import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.ProfileId
import kotlin.uuid.Uuid

@JvmInline
value class GroupId(
    val value: Uuid,
)

data class Group(
    val id: GroupId,
    val name: String,
    val members: Set<ProfileId>,
) {
    companion object {
        const val MAX_NAME_LENGTH = 64

        fun validName(name: String): String {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed.length > MAX_NAME_LENGTH) {
                throw DomainException.Invalid("A group name needs 1 to $MAX_NAME_LENGTH characters.")
            }
            return trimmed
        }
    }
}

interface GroupRepo {
    fun findAll(): List<Group>

    fun findById(id: GroupId): Group?

    fun findByName(name: String): Group?

    fun groupsOf(profileId: ProfileId): List<Group>

    fun save(group: Group): Group

    fun delete(id: GroupId)
}
