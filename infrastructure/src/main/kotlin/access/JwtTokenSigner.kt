package dev.nilsschlegel.sso.infrastructure.access

import dev.nilsschlegel.sso.domain.access.IdTokenRequest
import dev.nilsschlegel.sso.domain.access.TokenSigner
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.datetime.timestamp
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlin.time.Clock

object SigningKeys : Table("signing_keys") {
    val keyId = varchar("key_id", 64)
    val privateKey = binary("private_key")
    val publicKey = binary("public_key")
    val createdAt = timestamp("created_at")

    override val primaryKey: PrimaryKey = PrimaryKey(keyId)
}

class SigningKey(
    val keyId: String,
    val privateKey: RSAPrivateKey,
    val publicKey: RSAPublicKey,
)

interface SigningKeySource {
    fun current(): SigningKey
}

class DatabaseSigningKeySource(
    private val clock: Clock = Clock.System,
) : SigningKeySource {
    @Volatile
    private var cached: SigningKey? = null

    override fun current(): SigningKey =
        cached ?: synchronized(this) {
            cached ?: transaction {
                val row = SigningKeys.selectAll().orderBy(SigningKeys.createdAt, SortOrder.DESC).firstOrNull()
                if (row != null) {
                    restore(row[SigningKeys.keyId], row[SigningKeys.privateKey], row[SigningKeys.publicKey])
                } else {
                    val pair = generateRsaKeyPair()
                    val key = SigningKey(keyIdOf(pair.public as RSAPublicKey), pair.private as RSAPrivateKey, pair.public as RSAPublicKey)
                    SigningKeys.insert {
                        it[keyId] = key.keyId
                        it[privateKey] = key.privateKey.encoded
                        it[publicKey] = key.publicKey.encoded
                        it[createdAt] = clock.now()
                    }
                    key
                }
            }.also { cached = it }
        }

    companion object {
        fun restore(
            keyId: String,
            privateKey: ByteArray,
            publicKey: ByteArray,
        ): SigningKey {
            val factory = KeyFactory.getInstance("RSA")
            return SigningKey(
                keyId,
                factory.generatePrivate(PKCS8EncodedKeySpec(privateKey)) as RSAPrivateKey,
                factory.generatePublic(X509EncodedKeySpec(publicKey)) as RSAPublicKey,
            )
        }
    }
}

fun generateRsaKeyPair(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

fun keyIdOf(publicKey: RSAPublicKey): String =
    base64Url(
        java.security.MessageDigest
            .getInstance("SHA-256")
            .digest(publicKey.encoded),
    ).take(16)

private fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

private fun unsigned(value: BigInteger): ByteArray {
    val bytes = value.toByteArray()
    return if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
}

class JwtTokenSigner(
    private val keys: SigningKeySource,
) : TokenSigner {
    override fun sign(request: IdTokenRequest): String {
        val key = keys.current()
        val claims = request.claims
        val header = json(mapOf("alg" to "RS256", "typ" to "JWT", "kid" to key.keyId))
        val payload =
            json(
                buildMap {
                    put("iss", request.issuer)
                    put("sub", claims.subject)
                    put("aud", request.audience)
                    put("iat", request.issuedAt.epochSeconds)
                    put("exp", request.expires.epochSeconds)
                    request.nonce?.let { put("nonce", it) }
                    put("name", claims.name)
                    put("preferred_username", claims.name)
                    claims.email?.let {
                        put("email", it)
                        put("email_verified", true)
                    }
                    claims.picture?.let { put("picture", it) }
                    put("groups", claims.groups)
                    put("roles", claims.roles)
                },
            )
        val input = "${base64Url(header.toByteArray())}.${base64Url(payload.toByteArray())}"
        val signature =
            Signature.getInstance("SHA256withRSA").run {
                initSign(key.privateKey)
                update(input.toByteArray())
                sign()
            }
        return "$input.${base64Url(signature)}"
    }

    override fun publicKeys(): List<Map<String, String>> {
        val key = keys.current()
        return listOf(
            mapOf(
                "kty" to "RSA",
                "use" to "sig",
                "alg" to "RS256",
                "kid" to key.keyId,
                "n" to base64Url(unsigned(key.publicKey.modulus)),
                "e" to base64Url(unsigned(key.publicKey.publicExponent)),
            ),
        )
    }

    companion object {
        fun json(value: Any?): String =
            when (value) {
                null -> "null"
                is String -> quote(value)
                is Number, is Boolean -> value.toString()
                is Map<*, *> -> value.entries.joinToString(",", "{", "}") { "${quote(it.key.toString())}:${json(it.value)}" }
                is Iterable<*> -> value.joinToString(",", "[", "]") { json(it) }
                else -> quote(value.toString())
            }

        private fun quote(text: String): String =
            buildString {
                append('"')
                text.forEach { char ->
                    when {
                        char == '"' -> append("\\\"")
                        char == '\\' -> append("\\\\")
                        char == '\n' -> append("\\n")
                        char == '\r' -> append("\\r")
                        char == '\t' -> append("\\t")
                        char < ' ' -> append("\\u%04x".format(char.code))
                        else -> append(char)
                    }
                }
                append('"')
            }
    }
}
