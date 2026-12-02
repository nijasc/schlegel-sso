package dev.nilsschlegel.sso.domain

import kotlin.time.Instant
import kotlin.uuid.Uuid

@JvmInline
value class ProfileId(
    val value: Uuid,
)

data class Profile(
    val id: ProfileId,
    val name: String,
    val email: String,
    val avatarKey: String?,
    val passwordHash: String?,
    val administrator: Boolean,
    val setupComplete: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    override fun toString(): String = "Profile(${id.value})"

    companion object {
        const val MIN_NAME_LENGTH = 3
        const val MAX_NAME_LENGTH = 64
        const val MAX_EMAIL_LENGTH = 256

        fun validName(name: String): String {
            val trimmed = name.trim()
            if (trimmed.length !in MIN_NAME_LENGTH..MAX_NAME_LENGTH) {
                throw DomainException.Invalid("A name needs $MIN_NAME_LENGTH to $MAX_NAME_LENGTH characters.")
            }
            return trimmed
        }

        fun validEmail(email: String): String {
            val trimmed = email.trim().lowercase()
            if (trimmed.length > MAX_EMAIL_LENGTH || !EMAIL.matches(trimmed)) {
                throw DomainException.Invalid("That is not an e-mail address.")
            }
            return trimmed
        }

        private val EMAIL = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""")
    }
}

interface ProfileRepo {
    fun findAll(): List<Profile>

    fun findById(id: ProfileId): Profile?

    fun findByName(name: String): Profile?

    fun findByEmail(email: String): Profile?

    fun insert(profile: Profile): Profile

    fun update(profile: Profile): Profile

    fun delete(id: ProfileId)

    fun count(): Long

    fun countAdministrators(): Long
}
