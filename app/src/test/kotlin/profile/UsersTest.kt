package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.app.FakeAvatarStore
import dev.nilsschlegel.sso.app.FakePasskeyRepo
import dev.nilsschlegel.sso.app.FakeProfileRepo
import dev.nilsschlegel.sso.app.FakeSessionRepo
import dev.nilsschlegel.sso.app.KNOWN_PASSWORD_HASH
import dev.nilsschlegel.sso.app.TestClock
import dev.nilsschlegel.sso.app.testProfile
import dev.nilsschlegel.sso.app.verifyPassword
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.profile.Avatar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

class UsersTest {
    private val clock = TestClock()
    private val profiles = FakeProfileRepo()
    private val passkeys = FakePasskeyRepo()
    private val sessions = FakeSessionRepo()
    private val avatars = FakeAvatarStore()
    private val listUsers = ListUsers(profiles, passkeys)
    private val createUser = CreateUser(profiles, clock)
    private val updateUser = UpdateUser(profiles, passkeys, clock)
    private val resetUser = ResetUser(profiles, passkeys, sessions, clock)
    private val deleteUser = DeleteUser(profiles, avatars)
    private val startSession = StartSession(sessions, clock)

    private val admin = profiles.add(testProfile("Root", administrator = true))
    private val user = profiles.add(testProfile("Alice"))

    @Test
    fun `every user administration needs an administrator`() {
        val target = user.id.value
        assertFailsWith<DomainException.Forbidden> { listUsers(user) }
        assertFailsWith<DomainException.Forbidden> { createUser(user, "Mallory", "mallory@example.com", true) }
        assertFailsWith<DomainException.Forbidden> { updateUser(user, target, "Alice", user.email, true) }
        assertFailsWith<DomainException.Forbidden> { resetUser(user, admin.id.value) }
        assertFailsWith<DomainException.Forbidden> { deleteUser(user, admin.id.value) }
        assertFalse(profiles.findById(user.id)!!.administrator)
        assertNotNull(profiles.findById(admin.id))
        assertEquals(2, profiles.count())
    }

    @Test
    fun `requireAdministrator only lets administrators through`() {
        requireAdministrator(admin)
        assertFailsWith<DomainException.Forbidden> { requireAdministrator(user) }
    }

    @Test
    fun `users are listed by name with their passkey count`() {
        profiles.add(testProfile("bob"))
        passkeys.add(user.id)
        passkeys.add(user.id)
        val overview = listUsers(admin)
        assertEquals(listOf("Alice", "bob", "Root"), overview.map { it.profile.name })
        assertEquals(listOf(2, 0, 0), overview.map { it.passkeys })
    }

    @Test
    fun `a created user gets a working generated password`() {
        val issued = createUser(admin, "  Dave ", "Dave@Example.com", false)
        val profile = issued.profile
        assertEquals("Dave", profile.name)
        assertEquals("dave@example.com", profile.email)
        assertFalse(profile.administrator)
        assertFalse(profile.setupComplete)
        assertEquals(clock.now, profile.createdAt)
        assertTrue(verifyPassword(issued.password, profile.passwordHash!!))
        assertEquals(profile, profiles.findById(profile.id))
        val started = SignInWithPassword(profiles, passkeys, startSession)(profile.id.value, issued.password)
        assertEquals(profile.id, started.session.profileId)
    }

    @Test
    fun `a created user may be an administrator`() {
        assertTrue(createUser(admin, "Eve", "eve@example.com", true).profile.administrator)
    }

    @Test
    fun `created users need a free name and e-mail`() {
        assertFailsWith<DomainException.Conflict> { createUser(admin, "alice", "other@example.com", false) }
        assertFailsWith<DomainException.Conflict> { createUser(admin, "Other", "ALICE@example.com", false) }
        assertEquals(2, profiles.count())
    }

    @Test
    fun `created users need a valid name and e-mail`() {
        assertFailsWith<DomainException.Invalid> { createUser(admin, "Al", "al@example.com", false) }
        assertFailsWith<DomainException.Invalid> { createUser(admin, "Alfred", "alfred", false) }
        assertEquals(2, profiles.count())
    }

    @Test
    fun `updating a user changes name e-mail and role`() {
        clock.advance(1.days)
        val updated = updateUser(admin, user.id.value, " Alicia ", "ALICIA@example.com", true)
        assertEquals("Alicia", updated.name)
        assertEquals("alicia@example.com", updated.email)
        assertTrue(updated.administrator)
        assertEquals(KNOWN_PASSWORD_HASH, updated.passwordHash)
        assertEquals(clock.now, updated.updatedAt)
        assertEquals(updated, profiles.findById(user.id))
    }

    @Test
    fun `updating a user may keep the own name and e-mail`() {
        val updated = updateUser(admin, user.id.value, "ALICE", user.email.uppercase(), false)
        assertEquals("ALICE", updated.name)
    }

    @Test
    fun `updating a user to a taken name or e-mail is a conflict`() {
        assertFailsWith<DomainException.Conflict> { updateUser(admin, user.id.value, "root", user.email, false) }
        assertFailsWith<DomainException.Conflict> { updateUser(admin, user.id.value, "Alice", admin.email, false) }
    }

    @Test
    fun `updating an unknown user is not found`() {
        assertFailsWith<DomainException.NotFound> { updateUser(admin, Uuid.random(), "Nobody", "no@example.com", false) }
    }

    @Test
    fun `an administrator cannot demote themselves`() {
        profiles.add(testProfile("Second", administrator = true))
        assertFailsWith<DomainException.Forbidden> { updateUser(admin, admin.id.value, "Root", admin.email, false) }
        assertTrue(profiles.findById(admin.id)!!.administrator)
    }

    @Test
    fun `the last administrator cannot be demoted`() {
        val staleActor = profiles.add(testProfile("Former", administrator = true))
        profiles.update(staleActor.copy(administrator = false))
        assertEquals(1, profiles.countAdministrators())
        assertFailsWith<DomainException.Forbidden> { updateUser(staleActor, admin.id.value, "Root", admin.email, false) }
        assertTrue(profiles.findById(admin.id)!!.administrator)
    }

    @Test
    fun `another administrator can be demoted while one remains`() {
        val second = profiles.add(testProfile("Second", administrator = true))
        val demoted = updateUser(admin, second.id.value, "Second", second.email, false)
        assertFalse(demoted.administrator)
        assertEquals(KNOWN_PASSWORD_HASH, demoted.passwordHash)
    }

    @Test
    fun `demoting a user with a passkey drops the password`() {
        val second = profiles.add(testProfile("Second", administrator = true))
        passkeys.add(second.id)
        val demoted = updateUser(admin, second.id.value, "Second", second.email, false)
        assertFalse(demoted.administrator)
        assertNull(demoted.passwordHash)
    }

    @Test
    fun `an administrator with a passkey keeps the password`() {
        val second = profiles.add(testProfile("Second", administrator = true))
        passkeys.add(second.id)
        assertEquals(KNOWN_PASSWORD_HASH, updateUser(admin, second.id.value, "Second", second.email, true).passwordHash)
    }

    @Test
    fun `resetting a user clears passkeys sessions and setup and issues a new password`() {
        passkeys.add(user.id, "user-key")
        passkeys.add(admin.id, "admin-key")
        startSession(user)
        val adminSession = startSession(admin)
        clock.advance(1.days)
        val issued = resetUser(admin, user.id.value)
        assertTrue(passkeys.findByProfile(user.id).isEmpty())
        assertNotNull(passkeys.find("admin-key"))
        assertEquals(listOf(adminSession.session.id), sessions.sessions.keys.toList())
        assertFalse(issued.profile.setupComplete)
        assertEquals(clock.now, issued.profile.updatedAt)
        assertTrue(verifyPassword(issued.password, issued.profile.passwordHash!!))
        assertEquals(issued.profile, profiles.findById(user.id))
    }

    @Test
    fun `an administrator cannot reset themselves`() {
        passkeys.add(admin.id)
        assertFailsWith<DomainException.Forbidden> { resetUser(admin, admin.id.value) }
        assertTrue(passkeys.hasAny(admin.id))
    }

    @Test
    fun `resetting an unknown user is not found`() {
        assertFailsWith<DomainException.NotFound> { resetUser(admin, Uuid.random()) }
    }

    @Test
    fun `an administrator cannot delete themselves`() {
        assertFailsWith<DomainException.Forbidden> { deleteUser(admin, admin.id.value) }
        assertNotNull(profiles.findById(admin.id))
    }

    @Test
    fun `deleting a user removes the profile and the avatar`() {
        avatars.put("avatars/alice/1", Avatar(byteArrayOf(1), "image/png"))
        val withAvatar = profiles.update(user.copy(avatarKey = "avatars/alice/1"))
        deleteUser(admin, withAvatar.id.value)
        assertNull(profiles.findById(user.id))
        assertEquals(listOf("avatars/alice/1"), avatars.deleted)
        assertTrue(avatars.avatars.isEmpty())
    }

    @Test
    fun `deleting a user without avatar leaves the store alone`() {
        deleteUser(admin, user.id.value)
        assertNull(profiles.findById(user.id))
        assertTrue(avatars.deleted.isEmpty())
    }

    @Test
    fun `deleting an unknown user is not found`() {
        assertFailsWith<DomainException.NotFound> { deleteUser(admin, Uuid.random()) }
    }
}
