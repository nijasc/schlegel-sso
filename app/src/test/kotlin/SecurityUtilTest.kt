package dev.nilsschlegel.sso.app

import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SecurityUtilTest {
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    @Test
    fun `a hashed password verifies with the same password`() {
        assertTrue(verifyPassword(KNOWN_PASSWORD, KNOWN_PASSWORD_HASH))
    }

    @Test
    fun `a hashed password rejects a different password`() {
        assertFalse(verifyPassword("correct horse battery stapl", KNOWN_PASSWORD_HASH))
        assertFalse(verifyPassword("", KNOWN_PASSWORD_HASH))
        assertFalse(verifyPassword(KNOWN_PASSWORD.uppercase(), KNOWN_PASSWORD_HASH))
    }

    @Test
    fun `the hash names scheme and iterations and carries salt and key`() {
        val parts = KNOWN_PASSWORD_HASH.split('$')
        assertEquals(4, parts.size)
        assertEquals("pbkdf2-sha256", parts[0])
        assertEquals("600000", parts[1])
        assertEquals(16, Base64.getUrlDecoder().decode(parts[2]).size)
        assertEquals(32, Base64.getUrlDecoder().decode(parts[3]).size)
        assertFalse(KNOWN_PASSWORD_HASH.contains(KNOWN_PASSWORD))
    }

    @Test
    fun `hashing the same password twice uses a different salt`() {
        val other = hashPassword(KNOWN_PASSWORD)
        assertNotEquals(KNOWN_PASSWORD_HASH, other)
        assertNotEquals(KNOWN_PASSWORD_HASH.split('$')[2], other.split('$')[2])
        assertTrue(verifyPassword(KNOWN_PASSWORD, other))
    }

    @Test
    fun `the iteration count stored in the hash is honoured`() {
        val salt = ByteArray(16) { it.toByte() }
        val key =
            SecretKeyFactory
                .getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec("secret".toCharArray(), salt, 1000, 256))
                .encoded
        val stored = "pbkdf2-sha256$1000$${encoder.encodeToString(salt)}$${encoder.encodeToString(key)}"
        assertTrue(verifyPassword("secret", stored))
        assertFalse(verifyPassword("secret", stored.replace("$1000$", "$1001$")))
    }

    @Test
    fun `malformed hashes never verify`() {
        val salt = KNOWN_PASSWORD_HASH.split('$')[2]
        val key = KNOWN_PASSWORD_HASH.split('$')[3]
        listOf(
            "",
            KNOWN_PASSWORD,
            "pbkdf2-sha256",
            "pbkdf2-sha256$600000$$salt",
            "bcrypt$600000$$salt$$key",
            "pbkdf2-sha256\$many$$salt$$key",
            "pbkdf2-sha256$600000$!!!$$key",
            "pbkdf2-sha256$600000$$salt$!!!",
            "pbkdf2-sha256$600000$$salt$$key\$extra",
        ).forEach { stored ->
            assertFalse(verifyPassword(KNOWN_PASSWORD, stored), stored)
        }
    }

    @Test
    fun `generated passwords are four groups of five unambiguous characters`() {
        val format = Regex("^[a-km-np-zA-HJ-NP-Z2-9]{5}(-[a-km-np-zA-HJ-NP-Z2-9]{5}){3}$")
        repeat(200) {
            val password = generatePassword()
            assertTrue(format.matches(password), password)
            assertTrue(password.none { it in "01ilIoO" }, password)
        }
    }

    @Test
    fun `generated passwords always mix upper case lower case and digits`() {
        repeat(200) {
            val password = generatePassword()
            assertTrue(password.any(Char::isUpperCase), password)
            assertTrue(password.any(Char::isLowerCase), password)
            assertTrue(password.any(Char::isDigit), password)
        }
    }

    @Test
    fun `generated passwords do not repeat`() {
        val passwords = List(500) { generatePassword() }
        assertEquals(passwords.size, passwords.toSet().size)
    }

    @Test
    fun `hashToken is the lower case hex sha256 of the token`() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hashToken("abc"))
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", hashToken(""))
    }

    @Test
    fun `hashToken is deterministic and differs per token`() {
        assertEquals(hashToken("token"), hashToken("token"))
        assertNotEquals(hashToken("token"), hashToken("token2"))
        assertTrue(Regex("^[0-9a-f]{64}$").matches(hashToken("token")))
    }

    @Test
    fun `session tokens are 32 random bytes in url safe base64`() {
        val tokens = List(100) { newSessionToken() }
        tokens.forEach {
            assertTrue(Regex("^[A-Za-z0-9_-]{43}$").matches(it), it)
            assertEquals(32, Base64.getUrlDecoder().decode(it).size)
        }
        assertEquals(tokens.size, tokens.toSet().size)
    }

    @Test
    fun `random secrets honour the requested byte count`() {
        assertEquals(12, Base64.getUrlDecoder().decode(randomSecret(12)).size)
        assertEquals(32, Base64.getUrlDecoder().decode(randomSecret()).size)
        assertEquals(16, randomSecret(12).length)
    }
}
