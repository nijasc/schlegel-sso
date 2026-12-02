package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.app.FakeAvatarStore
import dev.nilsschlegel.sso.app.FakePasskeyRepo
import dev.nilsschlegel.sso.app.FakeProfileRepo
import dev.nilsschlegel.sso.app.KNOWN_PASSWORD
import dev.nilsschlegel.sso.app.KNOWN_PASSWORD_HASH
import dev.nilsschlegel.sso.app.TestClock
import dev.nilsschlegel.sso.app.testProfile
import dev.nilsschlegel.sso.app.verifyPassword
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.profile.Avatar
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

class ProfilesTest {
    private val clock = TestClock()
    private val profiles = FakeProfileRepo()
    private val passkeys = FakePasskeyRepo()
    private val avatars = FakeAvatarStore()
    private val createOwner = CreateOwner(profiles, clock)
    private val completeSetup = CompleteSetup(profiles, passkeys, clock)
    private val rename = RenameProfile(profiles, clock)
    private val changePassword = ChangePassword(profiles, clock)
    private val setAvatar = SetAvatar(profiles, avatars, clock)
    private val removeAvatar = RemoveAvatar(profiles, avatars, clock)
    private val getAvatar = GetAvatar(profiles, avatars)
    private val listProfiles = ListProfiles(profiles)
    private val getProfile = GetProfile(profiles)

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 16)
    private val webp = "RIFF".toByteArray() + byteArrayOf(36, 0, 0, 0) + "WEBPVP8 ".toByteArray()

    @Test
    fun `the first profile becomes the owner administrator`() {
        val owner = createOwner("  Nils  ", " Nils@Example.COM ", "s3cret-password")
        assertEquals("Nils", owner.name)
        assertEquals("nils@example.com", owner.email)
        assertTrue(owner.administrator)
        assertFalse(owner.setupComplete)
        assertNull(owner.avatarKey)
        assertEquals(clock.now, owner.createdAt)
        assertEquals(clock.now, owner.updatedAt)
        assertTrue(verifyPassword("s3cret-password", owner.passwordHash!!))
        assertEquals(owner, profiles.findById(owner.id))
    }

    @Test
    fun `an owner can only be created while no profile exists`() {
        profiles.add(testProfile("Someone"))
        assertFailsWith<DomainException.Forbidden> { createOwner("Nils", "nils@example.com", "pw") }
        assertEquals(1, profiles.count())
    }

    @Test
    fun `an owner needs a valid name and e-mail`() {
        assertFailsWith<DomainException.Invalid> { createOwner("Ni", "nils@example.com", "pw") }
        assertFailsWith<DomainException.Invalid> { createOwner("Nils", "not-an-email", "pw") }
        assertEquals(0, profiles.count())
    }

    @Test
    fun `a non administrator needs a passkey to complete the setup`() {
        val user = profiles.add(testProfile("Alice", setupComplete = false))
        assertFailsWith<DomainException.Forbidden> { completeSetup(user, "Alice") }
        assertFalse(profiles.findById(user.id)!!.setupComplete)
    }

    @Test
    fun `a non administrator with a passkey completes the setup and picks a name`() {
        val user = profiles.add(testProfile("Alice", setupComplete = false))
        passkeys.add(user.id)
        clock.advance(1.days)
        val done = completeSetup(user, " Alice Smith ")
        assertTrue(done.setupComplete)
        assertEquals("Alice Smith", done.name)
        assertEquals(clock.now, done.updatedAt)
        assertEquals(done, profiles.findById(user.id))
    }

    @Test
    fun `an administrator completes the setup without a passkey`() {
        val admin = profiles.add(testProfile("Root", administrator = true, setupComplete = false))
        assertTrue(completeSetup(admin, "Root").setupComplete)
    }

    @Test
    fun `the setup name must not be taken by another profile ignoring case`() {
        profiles.add(testProfile("Bob"))
        val admin = profiles.add(testProfile("Root", administrator = true, setupComplete = false))
        assertFailsWith<DomainException.Conflict> { completeSetup(admin, "BOB") }
    }

    @Test
    fun `the setup may keep the own name in another case`() {
        val admin = profiles.add(testProfile("Root", administrator = true, setupComplete = false))
        assertEquals("ROOT", completeSetup(admin, "ROOT").name)
    }

    @Test
    fun `the setup name is validated`() {
        val admin = profiles.add(testProfile("Root", administrator = true, setupComplete = false))
        assertFailsWith<DomainException.Invalid> { completeSetup(admin, "  ab ") }
    }

    @Test
    fun `renaming trims the name and stamps the update`() {
        val user = profiles.add(testProfile("Alice"))
        clock.advance(1.days)
        val renamed = rename(user, "  Alicia ")
        assertEquals("Alicia", renamed.name)
        assertEquals(clock.now, renamed.updatedAt)
        assertEquals(renamed, profiles.findById(user.id))
    }

    @Test
    fun `renaming to a taken name is a conflict ignoring case`() {
        profiles.add(testProfile("Bob"))
        val user = profiles.add(testProfile("Alice"))
        assertFailsWith<DomainException.Conflict> { rename(user, "bOb") }
        assertEquals("Alice", profiles.findById(user.id)!!.name)
    }

    @Test
    fun `renaming checks the length`() {
        val user = profiles.add(testProfile("Alice"))
        assertFailsWith<DomainException.Invalid> { rename(user, "ab") }
        assertFailsWith<DomainException.Invalid> { rename(user, "x".repeat(65)) }
        assertEquals("x".repeat(64), rename(user, "x".repeat(64)).name)
    }

    @Test
    fun `only administrators change a password`() {
        val user = profiles.add(testProfile("Alice"))
        assertFailsWith<DomainException.Forbidden> { changePassword(user, KNOWN_PASSWORD, "new password") }
        assertEquals(KNOWN_PASSWORD_HASH, profiles.findById(user.id)!!.passwordHash)
    }

    @Test
    fun `changing a password needs the current one`() {
        val admin = profiles.add(testProfile("Root", administrator = true))
        assertFailsWith<DomainException.Forbidden> { changePassword(admin, "wrong", "new password") }
        assertEquals(KNOWN_PASSWORD_HASH, profiles.findById(admin.id)!!.passwordHash)
    }

    @Test
    fun `changing a password stores a new hash`() {
        val admin = profiles.add(testProfile("Root", administrator = true))
        clock.advance(1.days)
        val changed = changePassword(admin, KNOWN_PASSWORD, "new password")
        assertTrue(verifyPassword("new password", changed.passwordHash!!))
        assertFalse(verifyPassword(KNOWN_PASSWORD, changed.passwordHash!!))
        assertEquals(clock.now, changed.updatedAt)
        assertEquals(changed, profiles.findById(admin.id))
    }

    @Test
    fun `an administrator without a password may set one without a current password`() {
        val admin = profiles.add(testProfile("Root", administrator = true, passwordHash = null))
        val changed = changePassword(admin, "", "first password")
        assertTrue(verifyPassword("first password", changed.passwordHash!!))
    }

    @Test
    fun `png jpeg and webp avatars are recognised by their magic bytes`() {
        assertEquals("image/png", SetAvatar.imageType(png))
        assertEquals("image/jpeg", SetAvatar.imageType(jpeg))
        assertEquals("image/webp", SetAvatar.imageType(webp))
    }

    @Test
    fun `other content is not recognised as an image`() {
        listOf(
            ByteArray(0),
            byteArrayOf(0x89.toByte(), 0x50, 0x4E),
            "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".toByteArray(),
            "<?xml version=\"1.0\"?><svg/>".toByteArray(),
            "hello world".toByteArray(),
            "GIF89a......".toByteArray(),
            "RIFF$\u0000\u0000\u0000WAVEfmt ".toByteArray(),
            "RIFFWEBP".toByteArray(),
            byteArrayOf(0xFF.toByte(), 0xD8.toByte()),
        ).forEach { assertNull(SetAvatar.imageType(it), it.decodeToString()) }
    }

    @Test
    fun `setting an avatar stores it under a profile key`() {
        val user = profiles.add(testProfile("Alice"))
        clock.advance(1.days)
        val updated = setAvatar(user, png)
        val key = assertNotNull(updated.avatarKey)
        assertTrue(key.startsWith("avatars/${user.id.value}/"), key)
        assertEquals(16, key.substringAfterLast('/').length)
        val stored = assertNotNull(avatars.get(key))
        assertContentEquals(png, stored.bytes)
        assertEquals("image/png", stored.contentType)
        assertEquals(clock.now, updated.updatedAt)
        assertEquals(updated, profiles.findById(user.id))
    }

    @Test
    fun `every content type is stored with its avatar`() {
        val user = profiles.add(testProfile("Alice"))
        assertEquals("image/jpeg", avatars.get(setAvatar(user, jpeg).avatarKey!!)!!.contentType)
        assertEquals("image/webp", avatars.get(setAvatar(user, webp).avatarKey!!)!!.contentType)
    }

    @Test
    fun `replacing an avatar deletes the old one`() {
        val user = profiles.add(testProfile("Alice"))
        val first = setAvatar(user, png)
        val second = setAvatar(first, jpeg)
        assertNotEquals(first.avatarKey, second.avatarKey)
        assertEquals(listOf(first.avatarKey!!), avatars.deleted)
        assertNull(avatars.get(first.avatarKey!!))
        assertNotNull(avatars.get(second.avatarKey!!))
    }

    @Test
    fun `svg and text avatars are rejected`() {
        val user = profiles.add(testProfile("Alice"))
        assertFailsWith<DomainException.Invalid> { setAvatar(user, "<svg></svg>".toByteArray()) }
        assertFailsWith<DomainException.Invalid> { setAvatar(user, "just text".toByteArray()) }
        assertFailsWith<DomainException.Invalid> { setAvatar(user, ByteArray(0)) }
        assertTrue(avatars.avatars.isEmpty())
        assertNull(profiles.findById(user.id)!!.avatarKey)
    }

    @Test
    fun `avatars larger than one megabyte are rejected`() {
        val user = profiles.add(testProfile("Alice"))
        val tooLarge = png + ByteArray(SetAvatar.MAX_AVATAR_BYTES + 1 - png.size)
        assertFailsWith<DomainException.Invalid> { setAvatar(user, tooLarge) }
        assertTrue(avatars.avatars.isEmpty())
    }

    @Test
    fun `an avatar of exactly one megabyte is accepted`() {
        val user = profiles.add(testProfile("Alice"))
        val exact = png + ByteArray(1024 * 1024 - png.size)
        assertNotNull(setAvatar(user, exact).avatarKey)
    }

    @Test
    fun `removing an avatar clears the key and deletes the image`() {
        val user = profiles.add(testProfile("Alice"))
        val withAvatar = setAvatar(user, png)
        clock.advance(1.days)
        val removed = removeAvatar(withAvatar)
        assertNull(removed.avatarKey)
        assertEquals(clock.now, removed.updatedAt)
        assertEquals(listOf(withAvatar.avatarKey!!), avatars.deleted)
        assertTrue(avatars.avatars.isEmpty())
        assertNull(profiles.findById(user.id)!!.avatarKey)
    }

    @Test
    fun `removing a missing avatar changes nothing`() {
        val user = profiles.add(testProfile("Alice"))
        assertSame(user, removeAvatar(user))
        assertEquals(0, profiles.updates)
        assertTrue(avatars.deleted.isEmpty())
    }

    @Test
    fun `an avatar can be read by profile id`() {
        val user = setAvatar(profiles.add(testProfile("Alice")), png)
        val avatar = getAvatar(user.id.value)
        assertContentEquals(png, avatar.bytes)
        assertEquals("image/png", avatar.contentType)
    }

    @Test
    fun `reading a missing avatar is not found`() {
        val user = profiles.add(testProfile("Alice"))
        assertFailsWith<DomainException.NotFound> { getAvatar(user.id.value) }
        val dangling = profiles.add(testProfile("Bob", avatarKey = "avatars/gone"))
        assertFailsWith<DomainException.NotFound> { getAvatar(dangling.id.value) }
        assertFailsWith<DomainException.NotFound> { getAvatar(Uuid.random()) }
    }

    @Test
    fun `an avatar read returns what the store holds`() {
        val user = profiles.add(testProfile("Alice", avatarKey = "avatars/x/y"))
        avatars.put("avatars/x/y", Avatar(jpeg, "image/jpeg"))
        assertEquals("image/jpeg", getAvatar(user.id.value).contentType)
    }

    @Test
    fun `profiles are listed by name ignoring case`() {
        profiles.add(testProfile("charlie"))
        profiles.add(testProfile("Alice"))
        profiles.add(testProfile("bob"))
        assertEquals(listOf("Alice", "bob", "charlie"), listProfiles().map { it.name })
    }

    @Test
    fun `a profile is read by id`() {
        val user = profiles.add(testProfile("Alice"))
        assertEquals(user, getProfile(user.id.value))
        assertFailsWith<DomainException.NotFound> { getProfile(Uuid.random()) }
    }
}
