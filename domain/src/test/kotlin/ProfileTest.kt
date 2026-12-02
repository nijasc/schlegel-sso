package dev.nilsschlegel.sso.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.time.Instant
import kotlin.uuid.Uuid

class ProfileTest {
    @Test
    fun `a valid name is trimmed`() {
        assertEquals("Alice", Profile.validName("  Alice \t"))
    }

    @Test
    fun `a name needs three to sixty four characters`() {
        assertEquals("abc", Profile.validName("abc"))
        assertEquals("a".repeat(64), Profile.validName("a".repeat(64)))
        listOf("", "   ", "ab", "  ab  ", "a".repeat(65)).forEach {
            assertFailsWith<DomainException.Invalid>(it) { Profile.validName(it) }
        }
    }

    @Test
    fun `the name length is measured after trimming`() {
        assertEquals("a".repeat(64), Profile.validName("  " + "a".repeat(64) + "  "))
    }

    @Test
    fun `a valid e-mail is trimmed and lower cased`() {
        assertEquals("alice@example.com", Profile.validEmail("  Alice@Example.COM "))
        assertEquals("a.b+tag@sub.example.co.uk", Profile.validEmail("a.b+tag@sub.example.co.uk"))
    }

    @Test
    fun `malformed e-mails are rejected`() {
        listOf(
            "",
            "alice",
            "alice@",
            "@example.com",
            "alice@example",
            "alice@@example.com",
            "ali ce@example.com",
            "alice@exa mple.com",
            "alice@example.",
            "alice@.com",
        ).forEach {
            assertFailsWith<DomainException.Invalid>(it) { Profile.validEmail(it) }
        }
    }

    @Test
    fun `e-mails longer than 256 characters are rejected`() {
        val domain = "@example.com"
        assertEquals(256, Profile.validEmail("a".repeat(256 - domain.length) + domain).length)
        assertFailsWith<DomainException.Invalid> { Profile.validEmail("a".repeat(257 - domain.length) + domain) }
    }

    @Test
    fun `a profile never prints its password hash`() {
        val profile =
            Profile(
                id = ProfileId(Uuid.random()),
                name = "Alice",
                email = "alice@example.com",
                avatarKey = null,
                passwordHash = "pbkdf2-sha256\$1\$salt\$secret-hash",
                administrator = false,
                setupComplete = true,
                createdAt = Instant.fromEpochSeconds(0),
                updatedAt = Instant.fromEpochSeconds(0),
            )
        assertFalse(profile.toString().contains("secret-hash"))
        assertEquals("Profile(${profile.id.value})", profile.toString())
    }

    @Test
    fun `domain exceptions carry their message`() {
        assertEquals("nope", DomainException.Forbidden("nope").message)
        assertEquals("missing", DomainException.NotFound("missing").message)
        assertEquals("taken", DomainException.Conflict("taken").message)
        assertEquals("bad", DomainException.Invalid("bad").message)
    }
}
