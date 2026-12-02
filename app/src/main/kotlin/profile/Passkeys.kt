package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.ProfileRepo
import dev.nilsschlegel.sso.domain.profile.Passkey
import dev.nilsschlegel.sso.domain.profile.PasskeyAssertion
import dev.nilsschlegel.sso.domain.profile.PasskeyCeremony
import dev.nilsschlegel.sso.domain.profile.PasskeyRepo
import dev.nilsschlegel.sso.domain.profile.PasskeyVerifier
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.uuid.Uuid

class RelyingParty(
    val origin: String,
    val id: String,
)

enum class PasskeyPurpose { REGISTER, SIGN_IN }

class PasskeyChallenges(
    private val lifetime: Duration = 5.minutes,
    private val openPerProfile: Int = 20,
    private val clock: Clock = Clock.System,
) {
    private class Open(
        val purpose: PasskeyPurpose,
        val profileId: ProfileId,
        val challenge: ByteArray,
        val expires: Instant,
    )

    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val open = ConcurrentHashMap<String, Open>()

    fun issue(
        purpose: PasskeyPurpose,
        profileId: ProfileId,
    ): ByteArray {
        val now = clock.now()
        open.values.removeIf { it.expires <= now }
        val mine = open.entries.filter { it.value.purpose == purpose && it.value.profileId == profileId }
        mine.sortedBy { it.value.expires }.take((mine.size - openPerProfile + 1).coerceAtLeast(0)).forEach { open.remove(it.key) }
        val challenge = ByteArray(CHALLENGE_BYTES).also(random::nextBytes)
        open[encoder.encodeToString(challenge)] = Open(purpose, profileId, challenge, now + lifetime)
        return challenge
    }

    fun consume(
        purpose: PasskeyPurpose,
        profileId: ProfileId,
        challenge: ByteArray,
    ): ByteArray {
        val taken = open.remove(encoder.encodeToString(challenge))
        if (taken == null || taken.purpose != purpose || taken.profileId != profileId || taken.expires <= clock.now()) {
            throw DomainException.Forbidden("The passkey request has expired. Please try again.")
        }
        return taken.challenge
    }

    private companion object {
        const val CHALLENGE_BYTES = 32
    }
}

class PasskeyRegistrationOptions(
    val challenge: ByteArray,
    val userId: ByteArray,
    val userName: String,
    val userDisplayName: String,
    val excludeCredentialIds: List<String>,
)

class PasskeySignInOptions(
    val challenge: ByteArray,
    val allowCredentialIds: List<String>,
)

class StartPasskeyRegistration(
    private val passkeyRepo: PasskeyRepo,
    private val challenges: PasskeyChallenges,
) {
    operator fun invoke(profile: Profile): PasskeyRegistrationOptions =
        PasskeyRegistrationOptions(
            challenge = challenges.issue(PasskeyPurpose.REGISTER, profile.id),
            userId = profile.id.value.toByteArray(),
            userName = profile.email,
            userDisplayName = profile.name,
            excludeCredentialIds = passkeyRepo.findByProfile(profile.id).map { it.credentialId },
        )
}

class FinishPasskeyRegistration(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
    private val verifier: PasskeyVerifier,
    private val challenges: PasskeyChallenges,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        profile: Profile,
        relyingParty: RelyingParty,
        signedChallenge: ByteArray,
        clientDataJSON: ByteArray,
        attestationObject: ByteArray,
    ): Passkey {
        val challenge = challenges.consume(PasskeyPurpose.REGISTER, profile.id, signedChallenge)
        val verified =
            verifier.verifyRegistration(
                PasskeyCeremony(relyingParty.origin, relyingParty.id, challenge),
                clientDataJSON,
                attestationObject,
            )
        if (passkeyRepo.find(verified.credentialId) != null) {
            throw DomainException.Conflict("This passkey is already registered.")
        }
        val passkey =
            passkeyRepo.save(Passkey(verified.credentialId, profile.id, verified.credential, verified.signCount, clock.now()))
        if (!profile.administrator && profile.passwordHash != null) {
            profileRepo.update(profile.copy(passwordHash = null, updatedAt = clock.now()))
        }
        return passkey
    }
}

class ListPasskeys(
    private val passkeyRepo: PasskeyRepo,
) {
    operator fun invoke(profile: Profile): List<Passkey> = passkeyRepo.findByProfile(profile.id).sortedBy { it.createdAt }
}

class RemovePasskey(
    private val passkeyRepo: PasskeyRepo,
) {
    operator fun invoke(
        profile: Profile,
        credentialId: String,
    ) {
        val passkeys = passkeyRepo.findByProfile(profile.id)
        if (passkeys.none { it.credentialId == credentialId }) throw DomainException.NotFound("Could not find that passkey.")
        if (!profile.administrator && passkeys.size == 1) {
            throw DomainException.Forbidden("Your last passkey cannot be removed. Add another one first.")
        }
        passkeyRepo.delete(credentialId)
    }
}

class StartPasskeySignIn(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
    private val challenges: PasskeyChallenges,
) {
    operator fun invoke(id: Uuid): PasskeySignInOptions {
        val profile = profileRepo.require(id)
        val passkeys = passkeyRepo.findByProfile(profile.id)
        if (passkeys.isEmpty()) throw DomainException.Forbidden("This profile has no passkey. Sign in with the password.")
        return PasskeySignInOptions(challenges.issue(PasskeyPurpose.SIGN_IN, profile.id), passkeys.map { it.credentialId })
    }
}

class FinishPasskeySignIn(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
    private val verifier: PasskeyVerifier,
    private val challenges: PasskeyChallenges,
    private val startSession: StartSession,
) {
    operator fun invoke(
        id: Uuid,
        relyingParty: RelyingParty,
        signedChallenge: ByteArray,
        assertion: PasskeyAssertion,
    ): StartedSession {
        val profile = profileRepo.require(id)
        val challenge = challenges.consume(PasskeyPurpose.SIGN_IN, profile.id, signedChallenge)
        val passkey =
            passkeyRepo.find(assertion.credentialId)?.takeIf { it.profileId == profile.id }
                ?: throw DomainException.Forbidden("This passkey does not belong to ${profile.name}.")
        val ceremony = PasskeyCeremony(relyingParty.origin, relyingParty.id, challenge)
        val signCount = verifier.verifyAuthentication(ceremony, passkey, assertion)
        passkeyRepo.updateSignCount(passkey.credentialId, signCount)
        return startSession(profile)
    }
}
