package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.newSessionToken
import dev.nilsschlegel.sso.app.verifyPassword
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.ProfileRepo
import dev.nilsschlegel.sso.domain.profile.PasskeyRepo
import dev.nilsschlegel.sso.domain.profile.ProfileSession
import dev.nilsschlegel.sso.domain.profile.SessionRepo
import dev.nilsschlegel.sso.domain.profile.SignInMethods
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

internal fun ProfileRepo.require(id: Uuid): Profile =
    findById(ProfileId(id)) ?: throw DomainException.NotFound("Could not find profile with id: $id")

class GetSignInMethods(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
) {
    operator fun invoke(id: Uuid): SignInMethods {
        val profile = profileRepo.require(id)
        return SignInMethods(password = profile.passwordHash != null, passkey = passkeyRepo.hasAny(profile.id))
    }
}

class StartSession(
    private val sessionRepo: SessionRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(profile: Profile): StartedSession {
        val now = clock.now()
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
        val profile = profileRepo.require(id)
        if (!profile.administrator && passkeyRepo.hasAny(profile.id)) {
            throw DomainException.Forbidden("${profile.name} signs in with a passkey.")
        }
        val hash = profile.passwordHash ?: throw DomainException.Forbidden("${profile.name} has no password.")
        if (!verifyPassword(password, hash)) throw DomainException.Forbidden("The password is wrong.")
        return startSession(profile)
    }
}

private fun rotate(
    sessionRepo: SessionRepo,
    session: ProfileSession,
    now: Instant,
): Pair<String, ProfileSession>? {
    val token = newSessionToken()
    val rotated =
        session.copy(
            tokenHash = hashToken(token),
            tokenIssued = now,
            tokenExpires = minOf(now + ProfileSession.TOKEN_LIFETIME, session.signedInUntil),
            previousTokenHash = session.tokenHash,
            previousTokenExpires = minOf(now + ProfileSession.ROTATION_GRACE, session.tokenExpires),
        )
    return if (sessionRepo.rotate(rotated, session.tokenHash)) token to rotated else null
}

class ResolveSession(
    private val sessionRepo: SessionRepo,
    private val profileRepo: ProfileRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        token: String,
        refreshIfDue: Boolean,
    ): SignedIn? {
        val now = clock.now()
        val tokenHash = hashToken(token)
        val session = sessionRepo.findByToken(tokenHash, now) ?: return null
        if (!session.isActive(now)) {
            sessionRepo.delete(session.id)
            return null
        }
        val profile = profileRepo.findById(session.profileId) ?: return null
        if (refreshIfDue && session.tokenHash == tokenHash && session.isRefreshDue(now)) {
            val (newToken, rotated) = rotate(sessionRepo, session, now) ?: return SignedIn(profile, session)
            return SignedIn(profile, rotated, newToken)
        }
        return SignedIn(profile, session)
    }
}

class RefreshSession(
    private val sessionRepo: SessionRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(signedIn: SignedIn): SignedIn {
        val now = clock.now()
        if (!signedIn.session.isActive(now)) return signedIn
        val (newToken, rotated) = rotate(sessionRepo, signedIn.session, now) ?: return signedIn
        return SignedIn(signedIn.profile, rotated, newToken)
    }
}

class EndSession(
    private val sessionRepo: SessionRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(token: String) {
        val session = sessionRepo.findByToken(hashToken(token), clock.now()) ?: return
        sessionRepo.delete(session.id)
    }
}
