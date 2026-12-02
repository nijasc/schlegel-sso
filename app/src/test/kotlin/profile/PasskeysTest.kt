package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.app.FakePasskeyRepo
import dev.nilsschlegel.sso.app.FakePasskeyVerifier
import dev.nilsschlegel.sso.app.FakeProfileRepo
import dev.nilsschlegel.sso.app.FakeSessionRepo
import dev.nilsschlegel.sso.app.KNOWN_PASSWORD_HASH
import dev.nilsschlegel.sso.app.TestClock
import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.testProfile
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.profile.PasskeyAssertion
import dev.nilsschlegel.sso.domain.profile.VerifiedRegistration
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

class PasskeysTest {
    private val clock = TestClock()
    private val profiles = FakeProfileRepo()
    private val passkeys = FakePasskeyRepo()
    private val sessions = FakeSessionRepo()
    private val verifier = FakePasskeyVerifier()
    private val challenges = PasskeyChallenges(clock = clock)
    private val relyingParty = RelyingParty("https://sso.example.com", "sso.example.com")
    private val startRegistration = StartPasskeyRegistration(passkeys, challenges)
    private val finishRegistration = FinishPasskeyRegistration(profiles, passkeys, verifier, challenges, clock)
    private val listPasskeys = ListPasskeys(passkeys)
    private val removePasskey = RemovePasskey(passkeys)
    private val startSignIn = StartPasskeySignIn(profiles, passkeys, challenges)
    private val finishSignIn = FinishPasskeySignIn(profiles, passkeys, verifier, challenges, StartSession(sessions, clock))

    private val user = profiles.add(testProfile("Alice"))
    private val admin = profiles.add(testProfile("Root", administrator = true))

    private fun assertion(credentialId: String) =
        PasskeyAssertion(credentialId, byteArrayOf(1), byteArrayOf(2), byteArrayOf(3), user.id.value.toByteArray())

    @Test
    fun `an issued challenge is 32 bytes and can be consumed once`() {
        val challenge = challenges.issue(PasskeyPurpose.REGISTER, user.id)
        assertEquals(32, challenge.size)
        assertContentEquals(challenge, challenges.consume(PasskeyPurpose.REGISTER, user.id, challenge))
        assertFailsWith<DomainException.Forbidden> { challenges.consume(PasskeyPurpose.REGISTER, user.id, challenge) }
    }

    @Test
    fun `challenges differ on every issue`() {
        val first = challenges.issue(PasskeyPurpose.SIGN_IN, user.id)
        val second = challenges.issue(PasskeyPurpose.SIGN_IN, user.id)
        assertTrue(!first.contentEquals(second))
    }

    @Test
    fun `a challenge is valid for just under five minutes`() {
        val challenge = challenges.issue(PasskeyPurpose.SIGN_IN, user.id)
        clock.advance(5.minutes - 1.seconds)
        challenges.consume(PasskeyPurpose.SIGN_IN, user.id, challenge)
        val late = challenges.issue(PasskeyPurpose.SIGN_IN, user.id)
        clock.advance(5.minutes)
        assertFailsWith<DomainException.Forbidden> { challenges.consume(PasskeyPurpose.SIGN_IN, user.id, late) }
    }

    @Test
    fun `a challenge lifetime can be configured`() {
        val short = PasskeyChallenges(lifetime = 10.seconds, clock = clock)
        val challenge = short.issue(PasskeyPurpose.SIGN_IN, user.id)
        clock.advance(10.seconds)
        assertFailsWith<DomainException.Forbidden> { short.consume(PasskeyPurpose.SIGN_IN, user.id, challenge) }
    }

    @Test
    fun `a challenge is bound to its purpose`() {
        val challenge = challenges.issue(PasskeyPurpose.REGISTER, user.id)
        assertFailsWith<DomainException.Forbidden> { challenges.consume(PasskeyPurpose.SIGN_IN, user.id, challenge) }
    }

    @Test
    fun `a challenge is bound to its profile`() {
        val challenge = challenges.issue(PasskeyPurpose.SIGN_IN, user.id)
        assertFailsWith<DomainException.Forbidden> { challenges.consume(PasskeyPurpose.SIGN_IN, admin.id, challenge) }
    }

    @Test
    fun `a misused challenge is burned`() {
        val challenge = challenges.issue(PasskeyPurpose.SIGN_IN, user.id)
        assertFailsWith<DomainException.Forbidden> { challenges.consume(PasskeyPurpose.SIGN_IN, admin.id, challenge) }
        assertFailsWith<DomainException.Forbidden> { challenges.consume(PasskeyPurpose.SIGN_IN, user.id, challenge) }
    }

    @Test
    fun `an unknown challenge is refused`() {
        assertFailsWith<DomainException.Forbidden> { challenges.consume(PasskeyPurpose.SIGN_IN, user.id, ByteArray(32)) }
        assertFailsWith<DomainException.Forbidden> { challenges.consume(PasskeyPurpose.SIGN_IN, user.id, ByteArray(0)) }
    }

    @Test
    fun `at most twenty challenges stay open per profile and the newest are kept`() {
        val issued =
            List(25) {
                clock.advance(1.seconds)
                challenges.issue(PasskeyPurpose.SIGN_IN, user.id)
            }
        issued.take(5).forEach {
            assertFailsWith<DomainException.Forbidden> { challenges.consume(PasskeyPurpose.SIGN_IN, user.id, it) }
        }
        issued.drop(5).forEach { challenges.consume(PasskeyPurpose.SIGN_IN, user.id, it) }
    }

    @Test
    fun `the cap counts each profile and purpose on its own`() {
        val otherProfile = challenges.issue(PasskeyPurpose.SIGN_IN, admin.id)
        val otherPurpose = challenges.issue(PasskeyPurpose.REGISTER, user.id)
        repeat(30) {
            clock.advance(1.seconds)
            challenges.issue(PasskeyPurpose.SIGN_IN, user.id)
        }
        challenges.consume(PasskeyPurpose.SIGN_IN, admin.id, otherProfile)
        challenges.consume(PasskeyPurpose.REGISTER, user.id, otherPurpose)
    }

    @Test
    fun `a smaller cap keeps only the newest challenges`() {
        val capped = PasskeyChallenges(openPerProfile = 2, clock = clock)
        val first = capped.issue(PasskeyPurpose.SIGN_IN, user.id)
        clock.advance(1.seconds)
        val second = capped.issue(PasskeyPurpose.SIGN_IN, user.id)
        clock.advance(1.seconds)
        val third = capped.issue(PasskeyPurpose.SIGN_IN, user.id)
        assertFailsWith<DomainException.Forbidden> { capped.consume(PasskeyPurpose.SIGN_IN, user.id, first) }
        capped.consume(PasskeyPurpose.SIGN_IN, user.id, second)
        capped.consume(PasskeyPurpose.SIGN_IN, user.id, third)
    }

    @Test
    fun `registration options describe the profile and exclude its passkeys`() {
        passkeys.add(user.id, "existing")
        passkeys.add(admin.id, "foreign")
        val options = startRegistration(user)
        assertContentEquals(user.id.value.toByteArray(), options.userId)
        assertEquals(user.email, options.userName)
        assertEquals(user.name, options.userDisplayName)
        assertEquals(listOf("existing"), options.excludeCredentialIds)
        assertContentEquals(options.challenge, challenges.consume(PasskeyPurpose.REGISTER, user.id, options.challenge))
    }

    @Test
    fun `finishing a registration stores the passkey and drops the password of a non administrator`() {
        clock.advance(1.days)
        val options = startRegistration(user)
        val passkey = finishRegistration(user, relyingParty, options.challenge, byteArrayOf(1), byteArrayOf(2))
        assertEquals("credential-1", passkey.credentialId)
        assertEquals(user.id, passkey.profileId)
        assertContentEquals(byteArrayOf(9, 8, 7), passkey.credential)
        assertEquals(3, passkey.signCount)
        assertEquals(clock.now, passkey.createdAt)
        assertNotNull(passkeys.find("credential-1"))
        val stored = profiles.findById(user.id)!!
        assertNull(stored.passwordHash)
        assertEquals(clock.now, stored.updatedAt)
        val ceremony = verifier.registrationCeremonies.single()
        assertEquals("https://sso.example.com", ceremony.origin)
        assertEquals("sso.example.com", ceremony.rpId)
        assertContentEquals(options.challenge, ceremony.challenge)
    }

    @Test
    fun `finishing a registration keeps the password of an administrator`() {
        val options = startRegistration(admin)
        finishRegistration(admin, relyingParty, options.challenge, byteArrayOf(1), byteArrayOf(2))
        assertEquals(KNOWN_PASSWORD_HASH, profiles.findById(admin.id)!!.passwordHash)
        assertEquals(0, profiles.updates)
    }

    @Test
    fun `finishing a registration without a password does not touch the profile`() {
        val passkeyOnly = profiles.add(testProfile("Bob", passwordHash = null))
        val options = startRegistration(passkeyOnly)
        finishRegistration(passkeyOnly, relyingParty, options.challenge, byteArrayOf(1), byteArrayOf(2))
        assertEquals(0, profiles.updates)
    }

    @Test
    fun `registering an already known credential is a conflict`() {
        passkeys.add(admin.id, "credential-1")
        val options = startRegistration(user)
        assertFailsWith<DomainException.Conflict> {
            finishRegistration(user, relyingParty, options.challenge, byteArrayOf(1), byteArrayOf(2))
        }
        assertEquals(KNOWN_PASSWORD_HASH, profiles.findById(user.id)!!.passwordHash)
        assertEquals(admin.id, passkeys.find("credential-1")!!.profileId)
    }

    @Test
    fun `a registration needs a challenge issued for registration of that profile`() {
        val signInChallenge = challenges.issue(PasskeyPurpose.SIGN_IN, user.id)
        assertFailsWith<DomainException.Forbidden> {
            finishRegistration(user, relyingParty, signInChallenge, byteArrayOf(1), byteArrayOf(2))
        }
        val foreign = startRegistration(admin)
        assertFailsWith<DomainException.Forbidden> {
            finishRegistration(user, relyingParty, foreign.challenge, byteArrayOf(1), byteArrayOf(2))
        }
        assertTrue(verifier.registrationCeremonies.isEmpty())
        assertTrue(passkeys.passkeys.isEmpty())
    }

    @Test
    fun `a rejected registration stores nothing and keeps the password`() {
        verifier.reject = true
        val options = startRegistration(user)
        assertFailsWith<DomainException.Forbidden> {
            finishRegistration(user, relyingParty, options.challenge, byteArrayOf(1), byteArrayOf(2))
        }
        assertTrue(passkeys.passkeys.isEmpty())
        assertEquals(KNOWN_PASSWORD_HASH, profiles.findById(user.id)!!.passwordHash)
    }

    @Test
    fun `a second registration with the same challenge is refused`() {
        val options = startRegistration(admin)
        finishRegistration(admin, relyingParty, options.challenge, byteArrayOf(1), byteArrayOf(2))
        verifier.registration = VerifiedRegistration("credential-2", byteArrayOf(1), 0)
        assertFailsWith<DomainException.Forbidden> {
            finishRegistration(admin, relyingParty, options.challenge, byteArrayOf(1), byteArrayOf(2))
        }
    }

    @Test
    fun `passkeys are listed oldest first and only for the profile`() {
        passkeys.add(user.id, "newer", createdAt = clock.now + 1.days)
        passkeys.add(user.id, "older", createdAt = clock.now)
        passkeys.add(admin.id, "foreign")
        assertEquals(listOf("older", "newer"), listPasskeys(user).map { it.credentialId })
    }

    @Test
    fun `removing an unknown passkey is not found`() {
        passkeys.add(user.id, "mine")
        assertFailsWith<DomainException.NotFound> { removePasskey(user, "unknown") }
    }

    @Test
    fun `removing a passkey of another profile is not found`() {
        passkeys.add(user.id, "mine")
        passkeys.add(user.id, "mine-too")
        passkeys.add(admin.id, "foreign")
        assertFailsWith<DomainException.NotFound> { removePasskey(user, "foreign") }
        assertNotNull(passkeys.find("foreign"))
    }

    @Test
    fun `the last passkey of a non administrator cannot be removed`() {
        passkeys.add(user.id, "only")
        assertFailsWith<DomainException.Forbidden> { removePasskey(user, "only") }
        assertNotNull(passkeys.find("only"))
    }

    @Test
    fun `a non administrator may remove a passkey while another remains`() {
        passkeys.add(user.id, "first")
        passkeys.add(user.id, "second")
        removePasskey(user, "first")
        assertNull(passkeys.find("first"))
        assertNotNull(passkeys.find("second"))
    }

    @Test
    fun `an administrator may remove the last passkey`() {
        passkeys.add(admin.id, "only")
        removePasskey(admin, "only")
        assertNull(passkeys.find("only"))
    }

    @Test
    fun `a passkey sign in cannot start without a passkey`() {
        assertFailsWith<DomainException.Forbidden> { startSignIn(user.id.value) }
    }

    @Test
    fun `a passkey sign in of an unknown profile is not found`() {
        assertFailsWith<DomainException.NotFound> { startSignIn(Uuid.random()) }
    }

    @Test
    fun `a passkey sign in offers the passkeys of the profile`() {
        passkeys.add(user.id, "a")
        passkeys.add(user.id, "b")
        passkeys.add(admin.id, "c")
        val options = startSignIn(user.id.value)
        assertEquals(listOf("a", "b"), options.allowCredentialIds)
        assertEquals(32, options.challenge.size)
    }

    @Test
    fun `finishing a passkey sign in updates the sign count and starts a session`() {
        passkeys.add(user.id, "mine", signCount = 7)
        val options = startSignIn(user.id.value)
        val started = finishSignIn(user.id.value, relyingParty, options.challenge, assertion("mine"))
        assertEquals(42, passkeys.find("mine")!!.signCount)
        assertEquals(user.id, started.session.profileId)
        assertEquals(hashToken(started.token), started.session.tokenHash)
        assertEquals(1, sessions.sessions.size)
        val (ceremony, passkey, _) = verifier.authenticationCalls.single()
        assertContentEquals(options.challenge, ceremony.challenge)
        assertEquals("sso.example.com", ceremony.rpId)
        assertEquals("https://sso.example.com", ceremony.origin)
        assertEquals(7, passkey.signCount)
    }

    @Test
    fun `a passkey of another profile cannot sign in`() {
        passkeys.add(user.id, "mine")
        passkeys.add(admin.id, "foreign")
        val options = startSignIn(user.id.value)
        assertFailsWith<DomainException.Forbidden> {
            finishSignIn(user.id.value, relyingParty, options.challenge, assertion("foreign"))
        }
        assertTrue(verifier.authenticationCalls.isEmpty())
        assertTrue(sessions.sessions.isEmpty())
    }

    @Test
    fun `an unknown credential cannot sign in`() {
        passkeys.add(user.id, "mine")
        val options = startSignIn(user.id.value)
        assertFailsWith<DomainException.Forbidden> {
            finishSignIn(user.id.value, relyingParty, options.challenge, assertion("unknown"))
        }
    }

    @Test
    fun `a failed verification starts no session and keeps the sign count`() {
        passkeys.add(user.id, "mine", signCount = 7)
        verifier.reject = true
        val options = startSignIn(user.id.value)
        assertFailsWith<DomainException.Forbidden> {
            finishSignIn(user.id.value, relyingParty, options.challenge, assertion("mine"))
        }
        assertEquals(7, passkeys.find("mine")!!.signCount)
        assertTrue(sessions.sessions.isEmpty())
    }

    @Test
    fun `a passkey sign in needs a sign in challenge of that profile`() {
        passkeys.add(user.id, "mine")
        val registration = challenges.issue(PasskeyPurpose.REGISTER, user.id)
        assertFailsWith<DomainException.Forbidden> {
            finishSignIn(user.id.value, relyingParty, registration, assertion("mine"))
        }
        val foreign = challenges.issue(PasskeyPurpose.SIGN_IN, ProfileId(Uuid.random()))
        assertFailsWith<DomainException.Forbidden> {
            finishSignIn(user.id.value, relyingParty, foreign, assertion("mine"))
        }
        assertTrue(verifier.authenticationCalls.isEmpty())
    }

    @Test
    fun `a passkey sign in challenge cannot be replayed`() {
        passkeys.add(user.id, "mine")
        val options = startSignIn(user.id.value)
        finishSignIn(user.id.value, relyingParty, options.challenge, assertion("mine"))
        assertFailsWith<DomainException.Forbidden> {
            finishSignIn(user.id.value, relyingParty, options.challenge, assertion("mine"))
        }
        assertEquals(1, sessions.sessions.size)
    }

    @Test
    fun `an administrator with a passkey signs in with it too`() {
        passkeys.add(admin.id, "admin-key")
        val options = startSignIn(admin.id.value)
        val started = finishSignIn(admin.id.value, relyingParty, options.challenge, assertion("admin-key"))
        assertEquals(admin.id, started.profile.id)
    }
}
