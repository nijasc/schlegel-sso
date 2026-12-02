package dev.nilsschlegel.sso.infrastructure.profile

import com.webauthn4j.WebAuthnManager
import com.webauthn4j.converter.AttestedCredentialDataConverter
import com.webauthn4j.converter.util.ObjectConverter
import com.webauthn4j.credential.CredentialRecordImpl
import com.webauthn4j.data.AuthenticationParameters
import com.webauthn4j.data.AuthenticationRequest
import com.webauthn4j.data.PublicKeyCredentialParameters
import com.webauthn4j.data.PublicKeyCredentialType
import com.webauthn4j.data.RegistrationParameters
import com.webauthn4j.data.RegistrationRequest
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier
import com.webauthn4j.data.attestation.statement.NoneAttestationStatement
import com.webauthn4j.data.client.Origin
import com.webauthn4j.data.client.challenge.DefaultChallenge
import com.webauthn4j.server.ServerProperty
import com.webauthn4j.util.exception.WebAuthnException
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.profile.Passkey
import dev.nilsschlegel.sso.domain.profile.PasskeyAssertion
import dev.nilsschlegel.sso.domain.profile.PasskeyCeremony
import dev.nilsschlegel.sso.domain.profile.PasskeyVerifier
import dev.nilsschlegel.sso.domain.profile.VerifiedRegistration
import java.util.Base64

class WebAuthnPasskeyVerifier : PasskeyVerifier {
    private val objectConverter = ObjectConverter()
    private val manager = WebAuthnManager.createNonStrictWebAuthnManager(objectConverter)
    private val credentialConverter = AttestedCredentialDataConverter(objectConverter)
    private val algorithms =
        listOf(COSEAlgorithmIdentifier.ES256, COSEAlgorithmIdentifier.EdDSA, COSEAlgorithmIdentifier.RS256)
            .map { PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, it) }

    override fun verifyRegistration(
        ceremony: PasskeyCeremony,
        clientDataJSON: ByteArray,
        attestationObject: ByteArray,
    ): VerifiedRegistration {
        val data =
            verifying("The passkey could not be registered.") {
                manager.verify(
                    RegistrationRequest(attestationObject, clientDataJSON),
                    RegistrationParameters(ceremony.serverProperty(), algorithms, USER_VERIFICATION_REQUIRED, USER_PRESENCE_REQUIRED),
                )
            }
        val authenticatorData =
            data.attestationObject?.authenticatorData ?: throw DomainException.Forbidden("The passkey could not be registered.")
        val attested =
            authenticatorData.attestedCredentialData ?: throw DomainException.Forbidden("The passkey could not be registered.")
        return VerifiedRegistration(
            credentialId = encoder.encodeToString(attested.credentialId),
            credential = credentialConverter.convert(attested),
            signCount = authenticatorData.signCount,
        )
    }

    override fun verifyAuthentication(
        ceremony: PasskeyCeremony,
        passkey: Passkey,
        assertion: PasskeyAssertion,
    ): Long {
        val attested =
            runCatching { credentialConverter.convert(passkey.credential) }
                .getOrElse { throw DomainException.Forbidden("The passkey could not be verified.") }
        val record =
            CredentialRecordImpl(NoneAttestationStatement(), null, null, null, passkey.signCount, attested, null, null, null, null)
        val data =
            verifying("The passkey could not be verified.") {
                manager.verify(
                    AuthenticationRequest(
                        attested.credentialId,
                        assertion.userHandle,
                        assertion.authenticatorData,
                        assertion.clientDataJSON,
                        assertion.signature,
                    ),
                    AuthenticationParameters(
                        ceremony.serverProperty(),
                        record,
                        listOf(attested.credentialId),
                        USER_VERIFICATION_REQUIRED,
                        USER_PRESENCE_REQUIRED,
                    ),
                )
            }
        return data.authenticatorData?.signCount ?: passkey.signCount
    }

    private fun PasskeyCeremony.serverProperty() = ServerProperty(Origin.create(origin), rpId, DefaultChallenge(challenge))

    private inline fun <T> verifying(
        message: String,
        block: () -> T,
    ): T =
        try {
            block()
        } catch (e: WebAuthnException) {
            throw DomainException.Forbidden("$message ${e.message.orEmpty()}".trim())
        } catch (e: RuntimeException) {
            throw DomainException.Forbidden(message)
        }

    private companion object {
        const val USER_VERIFICATION_REQUIRED = true
        const val USER_PRESENCE_REQUIRED = true
        val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    }
}
