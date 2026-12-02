package dev.nilsschlegel.sso.infrastructure.profile

import com.webauthn4j.converter.AttestationObjectConverter
import com.webauthn4j.converter.AttestedCredentialDataConverter
import com.webauthn4j.converter.util.ObjectConverter
import com.webauthn4j.data.attestation.AttestationObject
import com.webauthn4j.data.attestation.authenticator.AAGUID
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData
import com.webauthn4j.data.attestation.authenticator.AuthenticatorData
import com.webauthn4j.data.attestation.authenticator.EC2COSEKey
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier
import com.webauthn4j.data.attestation.statement.NoneAttestationStatement
import com.webauthn4j.data.extension.authenticator.RegistrationExtensionAuthenticatorOutput
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.profile.Passkey
import dev.nilsschlegel.sso.domain.profile.PasskeyAssertion
import dev.nilsschlegel.sso.domain.profile.PasskeyCeremony
import java.nio.ByteBuffer
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant
import kotlin.uuid.Uuid

class WebAuthnPasskeyVerifierTest {
    private val verifier = WebAuthnPasskeyVerifier()
    private val objectConverter = ObjectConverter()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val origin = "https://sso.example.com"
    private val rpId = "sso.example.com"
    private val challenge = Random.nextBytes(32)
    private val ceremony = PasskeyCeremony(origin, rpId, challenge)
    private val keyPair: KeyPair =
        KeyPairGenerator
            .getInstance(
                "EC",
            ).apply { initialize(ECGenParameterSpec("secp256r1")) }
            .generateKeyPair()
    private val rawCredentialId = Random.nextBytes(16)
    private val credentialId = encoder.encodeToString(rawCredentialId)
    private val attested =
        AttestedCredentialData(
            AAGUID.ZERO,
            rawCredentialId,
            EC2COSEKey.create(keyPair.public as ECPublicKey, COSEAlgorithmIdentifier.ES256),
        )
    private val profileId = ProfileId(Uuid.random())

    private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun clientData(
        type: String,
        challenge: ByteArray = this.challenge,
        origin: String = this.origin,
    ): ByteArray =
        "{\"type\":\"$type\",\"challenge\":\"${encoder.encodeToString(challenge)}\",\"origin\":\"$origin\",\"crossOrigin\":false}"
            .toByteArray()

    private fun attestationObject(
        flags: Int = 0x45,
        rpId: String = this.rpId,
    ): ByteArray =
        AttestationObjectConverter(objectConverter).convertToBytes(
            AttestationObject(
                AuthenticatorData<RegistrationExtensionAuthenticatorOutput>(sha256(rpId.toByteArray()), flags.toByte(), 0L, attested),
                NoneAttestationStatement(),
            ),
        )

    private fun authenticatorData(
        signCount: Int,
        flags: Int = 0x05,
        rpId: String = this.rpId,
    ): ByteArray =
        ByteBuffer
            .allocate(37)
            .put(sha256(rpId.toByteArray()))
            .put(flags.toByte())
            .putInt(signCount)
            .array()

    private fun sign(
        authenticatorData: ByteArray,
        clientDataJSON: ByteArray,
    ): ByteArray =
        Signature.getInstance("SHA256withECDSA").run {
            initSign(keyPair.private)
            update(authenticatorData + sha256(clientDataJSON))
            sign()
        }

    private fun storedPasskey(signCount: Long = 0): Passkey =
        Passkey(
            credentialId,
            profileId,
            AttestedCredentialDataConverter(objectConverter).convert(attested),
            signCount,
            Instant.fromEpochSeconds(0),
        )

    private fun assertion(
        signCount: Int = 1,
        flags: Int = 0x05,
        clientDataJSON: ByteArray = clientData("webauthn.get"),
        rpId: String = this.rpId,
    ): PasskeyAssertion {
        val data = authenticatorData(signCount, flags, rpId)
        return PasskeyAssertion(credentialId, clientDataJSON, data, sign(data, clientDataJSON), profileId.value.toByteArray())
    }

    @Test
    fun `a well formed registration is verified`() {
        val registration = verifier.verifyRegistration(ceremony, clientData("webauthn.create"), attestationObject())
        assertEquals(credentialId, registration.credentialId)
        assertEquals(0, registration.signCount)
        val restored = AttestedCredentialDataConverter(objectConverter).convert(registration.credential)
        assertContentEquals(rawCredentialId, restored.credentialId)
    }

    @Test
    fun `a registered credential can be used to sign in`() {
        val registration = verifier.verifyRegistration(ceremony, clientData("webauthn.create"), attestationObject())
        val passkey =
            Passkey(registration.credentialId, profileId, registration.credential, registration.signCount, Instant.fromEpochSeconds(0))
        assertEquals(1, verifier.verifyAuthentication(ceremony, passkey, assertion(signCount = 1)))
    }

    @Test
    fun `a registration with the wrong challenge origin type or relying party is refused`() {
        val cases =
            listOf(
                clientData("webauthn.create", challenge = Random.nextBytes(32)) to attestationObject(),
                clientData("webauthn.create", origin = "https://evil.example.com") to attestationObject(),
                clientData("webauthn.get") to attestationObject(),
                clientData("webauthn.create") to attestationObject(rpId = "evil.example.com"),
            )
        cases.forEach { (clientDataJSON, attestation) ->
            assertFailsWith<DomainException.Forbidden> { verifier.verifyRegistration(ceremony, clientDataJSON, attestation) }
        }
    }

    @Test
    fun `a registration without user verification is refused`() {
        assertFailsWith<DomainException.Forbidden> {
            verifier.verifyRegistration(ceremony, clientData("webauthn.create"), attestationObject(flags = 0x41))
        }
    }

    @Test
    fun `garbage registrations are refused as forbidden`() {
        val validClientData = clientData("webauthn.create")
        val validAttestation = attestationObject()
        val leaks =
            garbage
                .flatMap { (label, bytes) ->
                    listOf(
                        "clientDataJSON $label" to { verifier.verifyRegistration(ceremony, bytes, validAttestation) },
                        "attestationObject $label" to { verifier.verifyRegistration(ceremony, validClientData, bytes) },
                        "both $label" to { verifier.verifyRegistration(ceremony, bytes, bytes) },
                    )
                }.mapNotNull { (label, call) -> leakOf(label, call) }
        assertEquals(emptyList(), leaks)
    }

    @Test
    fun `a valid assertion returns the new sign count`() {
        assertEquals(5, verifier.verifyAuthentication(ceremony, storedPasskey(signCount = 4), assertion(signCount = 5)))
    }

    @Test
    fun `an authenticator without a counter keeps the stored count`() {
        assertEquals(0, verifier.verifyAuthentication(ceremony, storedPasskey(signCount = 0), assertion(signCount = 0)))
    }

    @Test
    fun `a sign count that does not increase is refused`() {
        assertFailsWith<DomainException.Forbidden> {
            verifier.verifyAuthentication(ceremony, storedPasskey(signCount = 5), assertion(signCount = 5))
        }
        assertFailsWith<DomainException.Forbidden> {
            verifier.verifyAuthentication(ceremony, storedPasskey(signCount = 5), assertion(signCount = 3))
        }
    }

    @Test
    fun `an assertion without user verification is refused`() {
        assertFailsWith<DomainException.Forbidden> {
            verifier.verifyAuthentication(ceremony, storedPasskey(), assertion(flags = 0x01))
        }
    }

    @Test
    fun `an assertion for another challenge origin type or relying party is refused`() {
        listOf(
            assertion(clientDataJSON = clientData("webauthn.get", challenge = Random.nextBytes(32))),
            assertion(clientDataJSON = clientData("webauthn.get", origin = "https://evil.example.com")),
            assertion(clientDataJSON = clientData("webauthn.create")),
            assertion(rpId = "evil.example.com"),
        ).forEach {
            assertFailsWith<DomainException.Forbidden> { verifier.verifyAuthentication(ceremony, storedPasskey(), it) }
        }
    }

    @Test
    fun `an assertion with a tampered signature or data is refused`() {
        val good = assertion()
        val flipped = good.signature.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        val otherKey = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val foreignSignature =
            Signature.getInstance("SHA256withECDSA").run {
                initSign(otherKey.private)
                update(good.authenticatorData + sha256(good.clientDataJSON))
                sign()
            }
        val tamperedData = good.authenticatorData.copyOf().also { it[36] = 9 }
        listOf(
            PasskeyAssertion(credentialId, good.clientDataJSON, good.authenticatorData, flipped, good.userHandle),
            PasskeyAssertion(credentialId, good.clientDataJSON, good.authenticatorData, foreignSignature, good.userHandle),
            PasskeyAssertion(credentialId, good.clientDataJSON, tamperedData, good.signature, good.userHandle),
        ).forEach {
            assertFailsWith<DomainException.Forbidden> { verifier.verifyAuthentication(ceremony, storedPasskey(), it) }
        }
    }

    @Test
    fun `garbage assertions are refused as forbidden`() {
        val good = assertion()
        val leaks =
            garbage
                .flatMap { (label, bytes) ->
                    listOf(
                        "clientDataJSON $label" to
                            PasskeyAssertion(credentialId, bytes, good.authenticatorData, good.signature, good.userHandle),
                        "authenticatorData $label" to
                            PasskeyAssertion(credentialId, good.clientDataJSON, bytes, good.signature, good.userHandle),
                        "signature $label" to
                            PasskeyAssertion(credentialId, good.clientDataJSON, good.authenticatorData, bytes, good.userHandle),
                        "everything $label" to PasskeyAssertion(credentialId, bytes, bytes, bytes, bytes),
                        "everything without user handle $label" to PasskeyAssertion(credentialId, bytes, bytes, bytes, null),
                    )
                }.mapNotNull { (label, assertion) -> leakOf(label) { verifier.verifyAuthentication(ceremony, storedPasskey(), assertion) } }
        assertEquals(emptyList(), leaks)
    }

    private val garbage =
        listOf(
            "empty" to ByteArray(0),
            "single zero byte" to byteArrayOf(0),
            "37 random bytes" to Random(1).nextBytes(37),
            "64 random bytes" to Random(2).nextBytes(64),
            "4096 random bytes" to Random(3).nextBytes(4096),
            "empty json object" to "{}".toByteArray(),
            "json array" to "[]".toByteArray(),
            "json null" to "null".toByteArray(),
            "json with wrong types" to "{\"type\":1,\"challenge\":[],\"origin\":{}}".toByteArray(),
            "plain text" to "not json at all".toByteArray(),
            "truncated cbor map" to byteArrayOf(0xA1.toByte(), 0x63, 0x66, 0x6D, 0x74),
        )

    private fun leakOf(
        label: String,
        call: () -> Any,
    ): String? =
        when (val failure = runCatching(call).exceptionOrNull()) {
            is DomainException.Forbidden -> null
            null -> "$label was accepted"
            else -> "$label threw ${failure::class.qualifiedName}"
        }

    @Test
    fun `a garbage stored credential is refused as forbidden`() {
        listOf(ByteArray(0), byteArrayOf(1, 2, 3), Random.nextBytes(300)).forEach { credential ->
            val passkey = Passkey(credentialId, profileId, credential, 0, Instant.fromEpochSeconds(0))
            assertFailsWith<DomainException.Forbidden> { verifier.verifyAuthentication(ceremony, passkey, assertion()) }
        }
    }
}
