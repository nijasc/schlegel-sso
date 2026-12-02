package dev.nilsschlegel.sso.domain.profile

import dev.nilsschlegel.sso.domain.ProfileId
import kotlin.time.Instant

class Passkey(
    val credentialId: String,
    val profileId: ProfileId,
    val credential: ByteArray,
    val signCount: Long,
    val createdAt: Instant,
)

interface PasskeyRepo {
    fun hasAny(profileId: ProfileId): Boolean

    fun findByProfile(profileId: ProfileId): List<Passkey>

    fun find(credentialId: String): Passkey?

    fun save(passkey: Passkey): Passkey

    fun updateSignCount(
        credentialId: String,
        signCount: Long,
    )

    fun delete(credentialId: String)

    fun deleteByProfile(profileId: ProfileId)
}

class PasskeyCeremony(
    val origin: String,
    val rpId: String,
    val challenge: ByteArray,
)

class VerifiedRegistration(
    val credentialId: String,
    val credential: ByteArray,
    val signCount: Long,
)

class PasskeyAssertion(
    val credentialId: String,
    val clientDataJSON: ByteArray,
    val authenticatorData: ByteArray,
    val signature: ByteArray,
    val userHandle: ByteArray?,
)

interface PasskeyVerifier {
    fun verifyRegistration(
        ceremony: PasskeyCeremony,
        clientDataJSON: ByteArray,
        attestationObject: ByteArray,
    ): VerifiedRegistration

    fun verifyAuthentication(
        ceremony: PasskeyCeremony,
        passkey: Passkey,
        assertion: PasskeyAssertion,
    ): Long
}
