package dev.nilsschlegel.sso.domain.profile

import dev.nilsschlegel.sso.domain.ProfileId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.uuid.Uuid

data class ProfileSession(
    val id: Uuid,
    val profileId: ProfileId,
    val tokenHash: String,
    val tokenIssued: Instant,
    val tokenExpires: Instant,
    val previousTokenHash: String?,
    val previousTokenExpires: Instant?,
    val signedInUntil: Instant,
) {
    fun isActive(now: Instant): Boolean = now < tokenExpires && now < signedInUntil

    fun isRefreshDue(now: Instant): Boolean = now >= tokenIssued + REFRESH_AFTER

    companion object {
        val SIGN_IN_LIFETIME: Duration = 90.days
        val TOKEN_LIFETIME: Duration = 7.days
        val REFRESH_AFTER: Duration = 1.days
        val ROTATION_GRACE: Duration = 1.minutes
    }
}

interface SessionRepo {
    fun save(session: ProfileSession): ProfileSession

    fun findByToken(
        tokenHash: String,
        now: Instant,
    ): ProfileSession?

    fun update(session: ProfileSession): ProfileSession

    fun rotate(
        session: ProfileSession,
        expectedTokenHash: String,
    ): Boolean

    fun delete(id: Uuid)

    fun deleteByProfile(profileId: ProfileId)

    fun deleteExpired(now: Instant)
}

data class SignInMethods(
    val password: Boolean,
    val passkey: Boolean,
)
