package dev.nilsschlegel.sso.domain.access

import dev.nilsschlegel.sso.domain.ProfileId
import kotlin.time.Instant

data class AccessToken(
    val tokenHash: String,
    val profileId: ProfileId,
    val appId: AppId,
    val scopes: Set<String>,
    val expires: Instant,
)

interface AccessTokenRepo {
    fun save(token: AccessToken)

    fun find(tokenHash: String): AccessToken?

    fun deleteExpired(now: Instant)
}

data class IdentityClaims(
    val subject: String,
    val name: String,
    val email: String?,
    val picture: String?,
    val groups: List<String>,
    val roles: List<String>,
)

data class IdTokenRequest(
    val issuer: String,
    val audience: String,
    val claims: IdentityClaims,
    val nonce: String?,
    val issuedAt: Instant,
    val expires: Instant,
)

interface TokenSigner {
    fun sign(request: IdTokenRequest): String

    fun publicKeys(): List<Map<String, String>>
}
