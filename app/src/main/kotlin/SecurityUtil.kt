package dev.nilsschlegel.sso.app

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private const val PASSWORD_ALGORITHM = "PBKDF2WithHmacSHA256"
private const val PASSWORD_SCHEME = "pbkdf2-sha256"
private const val PASSWORD_ITERATIONS = 600_000
private const val SALT_BYTES = 16
private const val KEY_BITS = 256
private const val TOKEN_BYTES = 32
private const val CODE_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"
private const val PASSWORD_GROUPS = 4
private const val PASSWORD_GROUP_LENGTH = 5
private const val PASSWORD_ALPHABET = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"

private val secureRandom = SecureRandom()
private val encoder = Base64.getUrlEncoder().withoutPadding()
private val decoder = Base64.getUrlDecoder()

fun hashPassword(password: String): String {
    val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
    val hash = pbkdf2(password, salt, PASSWORD_ITERATIONS)
    return "$PASSWORD_SCHEME\$$PASSWORD_ITERATIONS\$${encoder.encodeToString(salt)}\$${encoder.encodeToString(hash)}"
}

fun verifyPassword(
    password: String,
    stored: String,
): Boolean {
    val parts = stored.split('$')
    if (parts.size != 4 || parts[0] != PASSWORD_SCHEME) return false
    val iterations = parts[1].toIntOrNull() ?: return false
    val salt = runCatching { decoder.decode(parts[2]) }.getOrNull() ?: return false
    val expected = runCatching { decoder.decode(parts[3]) }.getOrNull() ?: return false
    return MessageDigest.isEqual(pbkdf2(password, salt, iterations), expected)
}

private fun pbkdf2(
    password: String,
    salt: ByteArray,
    iterations: Int,
): ByteArray {
    val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
    try {
        return SecretKeyFactory.getInstance(PASSWORD_ALGORITHM).generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}

fun newSessionToken(): String = encoder.encodeToString(ByteArray(TOKEN_BYTES).also(secureRandom::nextBytes))

fun randomSecret(bytes: Int = TOKEN_BYTES): String = encoder.encodeToString(ByteArray(bytes).also(secureRandom::nextBytes))

fun randomCode(length: Int): String = (0 until length).map { CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)] }.joinToString("")

fun generatePassword(): String {
    val groups =
        (0 until PASSWORD_GROUPS).map {
            (0 until PASSWORD_GROUP_LENGTH).map { PASSWORD_ALPHABET[secureRandom.nextInt(PASSWORD_ALPHABET.length)] }.joinToString("")
        }
    val password = groups.joinToString("-")
    return if (password.any(Char::isUpperCase) &&
        password.any(Char::isLowerCase) &&
        password.any(Char::isDigit)
    ) {
        password
    } else {
        generatePassword()
    }
}

fun hashToken(token: String): String = MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).toHexString()
