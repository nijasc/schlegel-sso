package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.newSessionToken
import dev.nilsschlegel.sso.app.verifyPassword
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.profile.PasskeyRepo
import dev.nilsschlegel.sso.domain.profile.Profile
import dev.nilsschlegel.sso.domain.profile.ProfileId
import dev.nilsschlegel.sso.domain.profile.ProfileRepo
import dev.nilsschlegel.sso.domain.profile.ProfileSession
import dev.nilsschlegel.sso.domain.profile.SessionRepo
import dev.nilsschlegel.sso.domain.profile.SignInMethod
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

class StartedSession(
    val token: String,
    val session: ProfileSession,
    val profile: Profile,
)

class SignedIn(
    val profile: Profile,
    val session: ProfileSession,
    val newToken: String? = null,
)

class GetSignInMethod(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
) {
    operator fun invoke(id: Uuid): SignInMethod {
        val profileId = ProfileId(id)
        profileRepo.findById(profileId) ?: throw DomainException.NotFound("Could not find profile with id: $id")
        return if (passkeyRepo.hasAny(profileId)) SignInMethod.PASSKEY else SignInMethod.PASSWORD
    }
}

class StartSession(
    private val sessionRepo: SessionRepo,
) {
    operator fun invoke(profile: Profile): StartedSession {
        val now = Clock.System.now()
        sessionRepo.deleteExpired(now)
        val token = newSessionToken()
        val signedInUntil = now + ProfileSession.SIGN_IN_LIFETIME
        val session =
            sessionRepo.save(
                ProfileSession(
                    id = Uuid.random(),
                    profileId = profile.id,
                    tokenHash = hashToken(token),
                    tokenIssued = now,
                    tokenExpires = minOf(now + ProfileSession.TOKEN_LIFETIME, signedInUntil),
                    previousTokenHash = null,
                    previousTokenExpires = null,
                    signedInUntil = signedInUntil,
                ),
            )
        return StartedSession(token, session, profile)
    }
}

class SignInWithPassword(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
    private val startSession: StartSession,
) {
    operator fun invoke(
        id: Uuid,
        password: String,
    ): StartedSession {
        val profile = profileRepo.findById(ProfileId(id)) ?: throw DomainException.NotFound("Could not find profile with id: $id")
        if (passkeyRepo.hasAny(profile.id)) {
            throw DomainException.Forbidden("This profile signs in with its passkey.")
        }
        val hash = profile.passwordHash ?: throw DomainException.Forbidden("This profile has no password.")
        if (!verifyPassword(password, hash)) throw DomainException.Forbidden("The password is wrong.")
        return startSession(profile)
    }
}

private fun rotate(
    sessionRepo: SessionRepo,
    session: ProfileSession,
    now: Instant,
): Pair<String, ProfileSession> {
    val token = newSessionToken()
    val rotated =
        session.copy(
            tokenHash = hashToken(token),
            tokenIssued = now,
            tokenExpires = minOf(now + ProfileSession.TOKEN_LIFETIME, session.signedInUntil),
            previousTokenHash = session.tokenHash,
            previousTokenExpires = minOf(now + ProfileSession.ROTATION_GRACE, session.tokenExpires),
        )
    return token to sessionRepo.update(rotated)
}

class ResolveSession(
    private val sessionRepo: SessionRepo,
    private val profileRepo: ProfileRepo,
) {
    operator fun invoke(
        token: String,
        refreshIfDue: Boolean,
    ): SignedIn? {
        val now = Clock.System.now()
        val tokenHash = hashToken(token)
        val session = sessionRepo.findByToken(tokenHash, now) ?: return null
        if (!session.isActive(now)) {
            sessionRepo.delete(session.id)
            return null
        }
        val profile = profileRepo.findById(session.profileId) ?: return null
        if (refreshIfDue && session.tokenHash == tokenHash && session.isRefreshDue(now)) {
            val (newToken, rotated) = rotate(sessionRepo, session, now)
            return SignedIn(profile, rotated, newToken)
        }
        return SignedIn(profile, session)
    }
}

class RefreshSession(
    private val sessionRepo: SessionRepo,
) {
    operator fun invoke(signedIn: SignedIn): SignedIn {
        val now = Clock.System.now()
        if (!signedIn.session.isActive(now)) return signedIn
        val (newToken, rotated) = rotate(sessionRepo, signedIn.session, now)
        return SignedIn(signedIn.profile, rotated, newToken)
    }
}

class EndSession(
    private val sessionRepo: SessionRepo,
) {
    operator fun invoke(token: String) {
        val session = sessionRepo.findByToken(hashToken(token), Clock.System.now()) ?: return
        sessionRepo.delete(session.id)
    }
}
