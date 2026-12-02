package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.app.FakePasskeyRepo
import dev.nilsschlegel.sso.app.FakeProfileRepo
import dev.nilsschlegel.sso.app.FakeSessionRepo
import dev.nilsschlegel.sso.app.KNOWN_PASSWORD
import dev.nilsschlegel.sso.app.TestClock
import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.testProfile
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.profile.ProfileSession
import dev.nilsschlegel.sso.domain.profile.SignInMethods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

class SignInTest {
    private val clock = TestClock()
    private val profiles = FakeProfileRepo()
    private val sessions = FakeSessionRepo()
    private val passkeys = FakePasskeyRepo()
    private val startSession = StartSession(sessions, clock)
    private val signIn = SignInWithPassword(profiles, passkeys, startSession)
    private val resolve = ResolveSession(sessions, profiles, clock)
    private val refresh = RefreshSession(sessions, clock)
    private val end = EndSession(sessions, clock)
    private val methods = GetSignInMethods(profiles, passkeys)

    private val user = profiles.add(testProfile("Alice"))
    private val admin = profiles.add(testProfile("Root", administrator = true))

    @Test
    fun `sign in methods report a password only profile`() {
        assertEquals(SignInMethods(password = true, passkey = false), methods(user.id.value))
    }

    @Test
    fun `sign in methods report a passkey only profile`() {
        val passkeyUser = profiles.add(testProfile("Bob", passwordHash = null))
        passkeys.add(passkeyUser.id)
        assertEquals(SignInMethods(password = false, passkey = true), methods(passkeyUser.id.value))
    }

    @Test
    fun `sign in methods of an unknown profile are not found`() {
        assertFailsWith<DomainException.NotFound> { methods(Uuid.random()) }
    }

    @Test
    fun `a password sign in starts a session for the profile`() {
        val started = signIn(user.id.value, KNOWN_PASSWORD)
        assertEquals(user.id, started.profile.id)
        assertEquals(user.id, started.session.profileId)
        assertEquals(hashToken(started.token), started.session.tokenHash)
        assertEquals(started.session, sessions.sessions[started.session.id])
    }

    @Test
    fun `a non administrator with a passkey cannot sign in with the password`() {
        passkeys.add(user.id)
        assertFailsWith<DomainException.Forbidden> { signIn(user.id.value, KNOWN_PASSWORD) }
        assertTrue(sessions.sessions.isEmpty())
    }

    @Test
    fun `an administrator with a passkey may still sign in with the password`() {
        passkeys.add(admin.id)
        val started = signIn(admin.id.value, KNOWN_PASSWORD)
        assertEquals(admin.id, started.session.profileId)
    }

    @Test
    fun `a profile without a password cannot sign in with one`() {
        val noPassword = profiles.add(testProfile("Carol", passwordHash = null, administrator = true))
        assertFailsWith<DomainException.Forbidden> { signIn(noPassword.id.value, KNOWN_PASSWORD) }
    }

    @Test
    fun `a wrong password is refused without a session`() {
        assertFailsWith<DomainException.Forbidden> { signIn(user.id.value, "wrong") }
        assertTrue(sessions.sessions.isEmpty())
    }

    @Test
    fun `a password sign in for an unknown profile is not found`() {
        assertFailsWith<DomainException.NotFound> { signIn(Uuid.random(), KNOWN_PASSWORD) }
    }

    @Test
    fun `a new session lasts 90 days with a 7 day token`() {
        val started = startSession(user)
        val session = started.session
        assertEquals(clock.now, session.tokenIssued)
        assertEquals(clock.now + 7.days, session.tokenExpires)
        assertEquals(clock.now + 90.days, session.signedInUntil)
        assertNull(session.previousTokenHash)
        assertNull(session.previousTokenExpires)
        assertSame(user, started.profile)
    }

    @Test
    fun `every new session gets its own token`() {
        val first = startSession(user)
        val second = startSession(user)
        assertNotEquals(first.token, second.token)
        assertNotEquals(first.session.id, second.session.id)
        assertEquals(2, sessions.sessions.size)
    }

    @Test
    fun `starting a session removes expired sessions`() {
        val old = startSession(user)
        clock.advance(7.days)
        startSession(user)
        assertNull(sessions.sessions[old.session.id])
        assertEquals(1, sessions.sessions.size)
    }

    @Test
    fun `an unknown token resolves to nothing`() {
        assertNull(resolve("nope", refreshIfDue = true))
    }

    @Test
    fun `a fresh token resolves without rotation`() {
        val started = startSession(user)
        clock.advance(23.hours)
        val signedIn = assertNotNull(resolve(started.token, refreshIfDue = true))
        assertNull(signedIn.newToken)
        assertEquals(started.session, signedIn.session)
        assertEquals(user.id, signedIn.profile.id)
    }

    @Test
    fun `a token older than a day is rotated when refresh is requested`() {
        val started = startSession(user)
        clock.advance(1.days)
        val signedIn = assertNotNull(resolve(started.token, refreshIfDue = true))
        val newToken = assertNotNull(signedIn.newToken)
        assertNotEquals(started.token, newToken)
        assertEquals(hashToken(newToken), signedIn.session.tokenHash)
        assertEquals(started.session.tokenHash, signedIn.session.previousTokenHash)
        assertEquals(clock.now + 1.minutes, signedIn.session.previousTokenExpires)
        assertEquals(clock.now, signedIn.session.tokenIssued)
        assertEquals(clock.now + 7.days, signedIn.session.tokenExpires)
        assertEquals(started.session.signedInUntil, signedIn.session.signedInUntil)
        assertEquals(signedIn.session, sessions.sessions[started.session.id])
    }

    @Test
    fun `a token older than a day is not rotated when refresh is not requested`() {
        val started = startSession(user)
        clock.advance(2.days)
        val signedIn = assertNotNull(resolve(started.token, refreshIfDue = false))
        assertNull(signedIn.newToken)
        assertEquals(started.session, sessions.sessions[started.session.id])
    }

    @Test
    fun `the previous token stays valid for one minute after rotation`() {
        val started = startSession(user)
        clock.advance(1.days)
        val newToken = assertNotNull(resolve(started.token, refreshIfDue = true)?.newToken)
        clock.advance(59.seconds)
        val viaOld = assertNotNull(resolve(started.token, refreshIfDue = true))
        assertNull(viaOld.newToken)
        assertEquals(hashToken(newToken), viaOld.session.tokenHash)
        clock.advance(1.seconds)
        assertNull(resolve(started.token, refreshIfDue = true))
        assertNotNull(resolve(newToken, refreshIfDue = false))
    }

    @Test
    fun `the previous token grace never outlives the old token`() {
        val started = startSession(user)
        clock.advance(7.days - 30.seconds)
        val signedIn = assertNotNull(resolve(started.token, refreshIfDue = true))
        assertNotNull(signedIn.newToken)
        assertEquals(started.session.tokenExpires, signedIn.session.previousTokenExpires)
    }

    @Test
    fun `an expired token resolves to nothing and removes the session`() {
        val started = startSession(user)
        clock.advance(7.days)
        assertNull(resolve(started.token, refreshIfDue = true))
        assertTrue(sessions.sessions.isEmpty())
    }

    @Test
    fun `a token is never extended past the end of the sign in`() {
        val started = startSession(user)
        var token = started.token
        var session = started.session
        while (clock.now + 7.days <= started.session.signedInUntil) {
            clock.advance(6.days)
            val signedIn = assertNotNull(resolve(token, refreshIfDue = true))
            token = assertNotNull(signedIn.newToken)
            session = signedIn.session
            assertTrue(session.tokenExpires <= started.session.signedInUntil)
        }
        assertEquals(started.session.signedInUntil, session.tokenExpires)
        clock.now = started.session.signedInUntil - 1.seconds
        assertNotNull(resolve(token, refreshIfDue = false))
        clock.now = started.session.signedInUntil
        assertNull(resolve(token, refreshIfDue = true))
        assertTrue(sessions.sessions.isEmpty())
    }

    @Test
    fun `a session of a deleted profile resolves to nothing`() {
        val started = startSession(user)
        profiles.delete(user.id)
        assertNull(resolve(started.token, refreshIfDue = true))
    }

    @Test
    fun `refreshing rotates the token immediately`() {
        val started = startSession(user)
        val signedIn = assertNotNull(resolve(started.token, refreshIfDue = true))
        val refreshed = refresh(signedIn)
        val newToken = assertNotNull(refreshed.newToken)
        assertEquals(hashToken(newToken), refreshed.session.tokenHash)
        assertEquals(started.session.tokenHash, refreshed.session.previousTokenHash)
        assertEquals(refreshed.session, sessions.sessions[started.session.id])
        assertNotNull(resolve(started.token, refreshIfDue = false))
        assertNotNull(resolve(newToken, refreshIfDue = false))
    }

    @Test
    fun `refreshing an inactive session changes nothing`() {
        val started = startSession(user)
        val signedIn = assertNotNull(resolve(started.token, refreshIfDue = false))
        clock.advance(8.days)
        assertSame(signedIn, refresh(signedIn))
        assertEquals(started.session, sessions.sessions[started.session.id])
    }

    @Test
    fun `ending a session deletes it`() {
        val started = startSession(user)
        val other = startSession(user)
        end(started.token)
        assertNull(resolve(started.token, refreshIfDue = false))
        assertNotNull(resolve(other.token, refreshIfDue = false))
    }

    @Test
    fun `ending a session with the previous token during the grace deletes it`() {
        val started = startSession(user)
        clock.advance(1.days)
        val newToken = assertNotNull(resolve(started.token, refreshIfDue = true)?.newToken)
        end(started.token)
        assertNull(resolve(newToken, refreshIfDue = false))
    }

    @Test
    fun `ending an unknown session does nothing`() {
        startSession(user)
        end("unknown")
        assertEquals(1, sessions.sessions.size)
    }

    @Test
    fun `the session lifetimes match the documented policy`() {
        assertEquals(90.days, ProfileSession.SIGN_IN_LIFETIME)
        assertEquals(7.days, ProfileSession.TOKEN_LIFETIME)
        assertEquals(1.days, ProfileSession.REFRESH_AFTER)
        assertEquals(1.minutes, ProfileSession.ROTATION_GRACE)
    }

    @Test
    fun `sessions of other profiles are not affected by resolving`() {
        val mine = startSession(user)
        val theirs = startSession(admin)
        clock.advance(1.days)
        resolve(mine.token, refreshIfDue = true)
        assertEquals(theirs.session, sessions.sessions[theirs.session.id])
        assertEquals(ProfileId(admin.id.value), theirs.session.profileId)
    }

    @Test
    fun `a rotation that lost a race issues no token and keeps the winner`() {
        val started = startSession(user)
        clock.advance(1.days)
        val stale = assertNotNull(resolve(started.token, refreshIfDue = false))
        val winner = assertNotNull(refresh(stale).newToken)
        val loser = refresh(stale)
        assertNull(loser.newToken)
        assertEquals(hashToken(winner), sessions.sessions[started.session.id]?.tokenHash)
    }
}
