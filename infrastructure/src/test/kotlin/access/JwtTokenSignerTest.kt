package dev.nilsschlegel.sso.infrastructure.access

import dev.nilsschlegel.sso.domain.access.IdTokenRequest
import dev.nilsschlegel.sso.domain.access.IdentityClaims
import java.math.BigInteger
import java.security.KeyFactory
import java.security.Signature
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class JwtTokenSignerTest {
    private class FixedKeySource(
        val key: SigningKey,
    ) : SigningKeySource {
        override fun current(): SigningKey = key
    }

    private val decoder = Base64.getUrlDecoder()
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    private val pair = generateRsaKeyPair()
    private val key = SigningKey(keyIdOf(pair.public as RSAPublicKey), pair.private as RSAPrivateKey, pair.public as RSAPublicKey)
    private val signer = JwtTokenSigner(FixedKeySource(key))

    private val issuedAt = Instant.parse("2026-01-01T00:00:00Z")

    private fun request(
        email: String? = "alice@example.com",
        picture: String? = "https://sso.example.com/api/profiles/1/avatar?v=abc",
        nonce: String? = "nonce-1",
        name: String = "Alice",
    ) = IdTokenRequest(
        issuer = "https://sso.example.com",
        audience = "wiki-ab12c",
        claims =
            IdentityClaims(
                subject = "4b1d2f9e-0000-4000-8000-000000000001",
                name = name,
                email = email,
                picture = picture,
                groups = listOf("Editors", "Staff"),
                roles = listOf("read", "write"),
            ),
        nonce = nonce,
        issuedAt = issuedAt,
        expires = Instant.parse("2026-01-01T01:00:00Z"),
    )

    private fun parts(jwt: String): List<String> = jwt.split('.').also { assertEquals(3, it.size) }

    private fun decode(part: String): String = decoder.decode(part).decodeToString()

    private fun jwksPublicKey(): RSAPublicKey {
        val jwk = signer.publicKeys().single()
        val spec = RSAPublicKeySpec(BigInteger(1, decoder.decode(jwk["n"])), BigInteger(1, decoder.decode(jwk["e"])))
        return KeyFactory.getInstance("RSA").generatePublic(spec) as RSAPublicKey
    }

    private fun verifies(
        signingInput: String,
        signature: String,
    ): Boolean =
        Signature.getInstance("SHA256withRSA").run {
            initVerify(jwksPublicKey())
            update(signingInput.toByteArray())
            verify(decoder.decode(signature))
        }

    @Test
    fun `the header names the algorithm the type and the key id`() {
        val (header) = parts(signer.sign(request()))
        assertEquals("{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"${key.keyId}\"}", decode(header))
    }

    @Test
    fun `the payload carries every claim`() {
        val (_, payload) = parts(signer.sign(request()))
        assertEquals(
            "{\"iss\":\"https://sso.example.com\"," +
                "\"sub\":\"4b1d2f9e-0000-4000-8000-000000000001\"," +
                "\"aud\":\"wiki-ab12c\"," +
                "\"iat\":1767225600," +
                "\"exp\":1767229200," +
                "\"nonce\":\"nonce-1\"," +
                "\"name\":\"Alice\"," +
                "\"preferred_username\":\"Alice\"," +
                "\"email\":\"alice@example.com\"," +
                "\"email_verified\":true," +
                "\"picture\":\"https://sso.example.com/api/profiles/1/avatar?v=abc\"," +
                "\"groups\":[\"Editors\",\"Staff\"]," +
                "\"roles\":[\"read\",\"write\"]}",
            decode(payload),
        )
    }

    @Test
    fun `optional claims are left out when missing`() {
        val (_, payload) = parts(signer.sign(request(email = null, picture = null, nonce = null)))
        val json = decode(payload)
        assertFalse(json.contains("\"nonce\""))
        assertFalse(json.contains("\"email\""))
        assertFalse(json.contains("\"email_verified\""))
        assertFalse(json.contains("\"picture\""))
        assertFalse(json.contains("null"))
        assertTrue(json.contains("\"roles\":[\"read\",\"write\"]"))
    }

    @Test
    fun `empty groups and roles are written as empty arrays`() {
        val empty = request().let { it.copy(claims = it.claims.copy(groups = emptyList(), roles = emptyList())) }
        val json = decode(parts(signer.sign(empty))[1])
        assertTrue(json.contains("\"groups\":[],\"roles\":[]"), json)
    }

    @Test
    fun `the parts are url safe base64 without padding`() {
        parts(signer.sign(request(name = "Ä>>>???~~~"))).forEach {
            assertTrue(Regex("^[A-Za-z0-9_-]+$").matches(it), it)
        }
    }

    @Test
    fun `the signature verifies with the published key`() {
        val (header, payload, signature) = parts(signer.sign(request()))
        assertTrue(verifies("$header.$payload", signature))
    }

    @Test
    fun `a tampered payload no longer verifies`() {
        val (header, payload, signature) = parts(signer.sign(request()))
        val forged = encoder.encodeToString(decode(payload).replace("\"read\"", "\"admin\"").toByteArray())
        assertNotEquals(payload, forged)
        assertFalse(verifies("$header.$forged", signature))
    }

    @Test
    fun `a token signed with another key does not verify with the published key`() {
        val otherPair = generateRsaKeyPair()
        val otherKey = SigningKey("other", otherPair.private as RSAPrivateKey, otherPair.public as RSAPublicKey)
        val (header, payload, signature) = parts(JwtTokenSigner(FixedKeySource(otherKey)).sign(request()))
        assertFalse(verifies("$header.$payload", signature))
    }

    @Test
    fun `the published key describes the signing key`() {
        val jwk = signer.publicKeys().single()
        assertEquals("RSA", jwk["kty"])
        assertEquals("sig", jwk["use"])
        assertEquals("RS256", jwk["alg"])
        assertEquals(key.keyId, jwk["kid"])
        assertEquals("AQAB", jwk["e"])
        assertEquals(256, decoder.decode(jwk["n"]).size)
        assertEquals(key.publicKey.modulus, jwksPublicKey().modulus)
        assertEquals(6, jwk.size)
    }

    @Test
    fun `the key id is a short stable digest of the public key`() {
        val id = keyIdOf(key.publicKey)
        assertEquals(16, id.length)
        assertEquals(id, keyIdOf(key.publicKey))
        assertTrue(Regex("^[A-Za-z0-9_-]{16}$").matches(id))
        assertNotEquals(id, keyIdOf(generateRsaKeyPair().public as RSAPublicKey))
    }

    @Test
    fun `generated keys are 2048 bit rsa`() {
        assertEquals(2048, key.publicKey.modulus.bitLength())
        assertEquals("RSA", pair.private.algorithm)
    }

    @Test
    fun `a stored key restores to the same key`() {
        val restored = DatabaseSigningKeySource.restore(key.keyId, key.privateKey.encoded, key.publicKey.encoded)
        assertEquals(key.keyId, restored.keyId)
        assertContentEquals(key.privateKey.encoded, restored.privateKey.encoded)
        assertContentEquals(key.publicKey.encoded, restored.publicKey.encoded)
        val (header, payload, signature) = parts(JwtTokenSigner(FixedKeySource(restored)).sign(request()))
        assertTrue(verifies("$header.$payload", signature))
    }

    @Test
    fun `json escapes quotes backslashes and control characters`() {
        assertEquals("\"a\\\"b\\\\c\"", JwtTokenSigner.json("a\"b\\c"))
        assertEquals("\"\\n\\r\\t\"", JwtTokenSigner.json("\n\r\t"))
        assertEquals("\"\\u0000\\u0001\\u001f\"", JwtTokenSigner.json("\u0000\u0001\u001f"))
        assertEquals("\"\\u0008\\u000c\"", JwtTokenSigner.json("\b\u000c"))
    }

    @Test
    fun `json keeps printable and non ascii characters`() {
        assertEquals("\"Zoë </script> 日本 ü\"", JwtTokenSigner.json("Zoë </script> 日本 ü"))
        assertEquals("\" \"", JwtTokenSigner.json(" "))
        assertEquals("\"\u007f\"", JwtTokenSigner.json("\u007f"))
    }

    @Test
    fun `json writes scalars lists and maps`() {
        assertEquals("null", JwtTokenSigner.json(null))
        assertEquals("true", JwtTokenSigner.json(true))
        assertEquals("false", JwtTokenSigner.json(false))
        assertEquals("42", JwtTokenSigner.json(42))
        assertEquals("1767225600", JwtTokenSigner.json(1767225600L))
        assertEquals("[]", JwtTokenSigner.json(emptyList<String>()))
        assertEquals("{}", JwtTokenSigner.json(emptyMap<String, String>()))
        assertEquals("[1,\"a\",null,[true]]", JwtTokenSigner.json(listOf(1, "a", null, listOf(true))))
        assertEquals("{\"a\":{\"b\":[1,2]},\"c\":null}", JwtTokenSigner.json(linkedMapOf("a" to mapOf("b" to listOf(1, 2)), "c" to null)))
        assertEquals("[\"x\",\"y\"]", JwtTokenSigner.json(setOf("x", "y")))
    }

    @Test
    fun `json escapes map keys too`() {
        assertEquals("{\"a\\\"b\":1,\"2\":\"two\"}", JwtTokenSigner.json(linkedMapOf<Any, Any>("a\"b" to 1, 2 to "two")))
    }

    @Test
    fun `json quotes other objects by their text`() {
        assertEquals("\"2026-01-01T00:00:00Z\"", JwtTokenSigner.json(issuedAt))
        assertEquals("\"x\"", JwtTokenSigner.json('x'))
    }

    @Test
    fun `claims with special characters survive the round trip`() {
        val tricky = "Al\"ice\\\n\u0001"
        val json = decode(parts(signer.sign(request(name = tricky)))[1])
        assertTrue(json.contains("\"name\":\"Al\\\"ice\\\\\\n\\u0001\""), json)
    }
}
