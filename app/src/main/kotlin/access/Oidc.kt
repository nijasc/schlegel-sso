package dev.nilsschlegel.sso.app.access

import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.randomSecret
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.ProfileRepo
import dev.nilsschlegel.sso.domain.access.AccessToken
import dev.nilsschlegel.sso.domain.access.AccessTokenRepo
import dev.nilsschlegel.sso.domain.access.App
import dev.nilsschlegel.sso.domain.access.AppId
import dev.nilsschlegel.sso.domain.access.AppPermission
import dev.nilsschlegel.sso.domain.access.AppRepo
import dev.nilsschlegel.sso.domain.access.GrantRepo
import dev.nilsschlegel.sso.domain.access.GroupRepo
import dev.nilsschlegel.sso.domain.access.IdTokenRequest
import dev.nilsschlegel.sso.domain.access.IdentityClaims
import dev.nilsschlegel.sso.domain.access.TokenSigner
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class OAuthException(
    val error: String,
    override val message: String,
) : RuntimeException(message)

class AuthorizationRequest(
    val clientId: String,
    val redirectUri: String,
    val responseType: String,
    val scope: String,
    val state: String?,
    val nonce: String?,
    val codeChallenge: String?,
    val codeChallengeMethod: String?,
)

sealed interface AuthorizationCheck {
    class Rejected(
        val message: String,
    ) : AuthorizationCheck

    class RedirectError(
        val redirectUri: String,
        val error: String,
        val description: String,
        val state: String?,
    ) : AuthorizationCheck

    class Valid(
        val app: App,
        val request: AuthorizationRequest,
        val scopes: Set<String>,
    ) : AuthorizationCheck
}

sealed interface AuthorizationOutcome {
    class Denied(
        val app: App,
    ) : AuthorizationOutcome

    class Granted(
        val redirectUri: String,
        val code: String,
        val state: String?,
    ) : AuthorizationOutcome
}

class TokenSet(
    val accessToken: String,
    val idToken: String,
    val expiresIn: Long,
    val scope: String,
)

private class CodeGrant(
    val appId: AppId,
    val profileId: ProfileId,
    val redirectUri: String,
    val scopes: Set<String>,
    val nonce: String?,
    val codeChallenge: String?,
    val expires: Instant,
)

class AuthorizationCodes(
    private val lifetime: Duration = 1.minutes,
    private val clock: Clock = Clock.System,
) {
    private val open = ConcurrentHashMap<String, CodeGrant>()

    internal fun issue(data: CodeGrantData): String {
        val now = clock.now()
        open.values.removeIf { it.expires <= now }
        val code = randomSecret()
        open[hashToken(code)] =
            CodeGrant(data.appId, data.profileId, data.redirectUri, data.scopes, data.nonce, data.codeChallenge, now + lifetime)
        return code
    }

    internal fun consume(code: String): CodeGrantData? {
        val grant = open.remove(hashToken(code)) ?: return null
        if (grant.expires <= clock.now()) return null
        return CodeGrantData(grant.appId, grant.profileId, grant.redirectUri, grant.scopes, grant.nonce, grant.codeChallenge)
    }
}

internal class CodeGrantData(
    val appId: AppId,
    val profileId: ProfileId,
    val redirectUri: String,
    val scopes: Set<String>,
    val nonce: String?,
    val codeChallenge: String?,
)

internal fun s256(verifier: String): String =
    Base64
        .getUrlEncoder()
        .withoutPadding()
        .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

class ClaimsBuilder(
    private val groupRepo: GroupRepo,
    private val grantRepo: GrantRepo,
) {
    fun accessOf(
        profile: Profile,
        app: App,
    ): Set<AppPermission>? {
        val groupIds = groupRepo.groupsOf(profile.id).map { it.id }.toSet()
        val grants = grantRepo.findByApp(app.id).filter { it.groupId in groupIds }
        if (grants.isEmpty()) return null
        return grants.flatMap { it.permissions }.toSortedSet()
    }

    fun claims(
        profile: Profile,
        app: App,
        scopes: Set<String>,
        issuer: String,
    ): IdentityClaims =
        IdentityClaims(
            subject = profile.id.value.toString(),
            name = profile.name,
            email = if ("email" in scopes) profile.email else null,
            picture = profile.avatarKey?.let { "$issuer/api/profiles/${profile.id.value}/avatar?v=${it.substringAfterLast('/')}" },
            groups =
                groupRepo
                    .groupsOf(profile.id)
                    .map { it.name }
                    .sorted(),
            roles = accessOf(profile, app)?.map { it.claim }?.sorted() ?: emptyList(),
        )
}

class CheckAuthorization(
    private val appRepo: AppRepo,
) {
    operator fun invoke(request: AuthorizationRequest): AuthorizationCheck {
        val app = appRepo.findByClientId(request.clientId) ?: return AuthorizationCheck.Rejected("This app is not known.")
        if (request.redirectUri !in app.redirectUris) {
            return AuthorizationCheck.Rejected("${app.name} asked to return to an address it is not allowed to use.")
        }

        fun error(
            code: String,
            description: String,
        ) = AuthorizationCheck.RedirectError(request.redirectUri, code, description, request.state)
        if (request.responseType != "code") return error("unsupported_response_type", "Only the code flow is supported.")
        val scopes =
            request.scope
                .split(' ')
                .filter { it.isNotBlank() }
                .toSet()
        if ("openid" !in scopes) return error("invalid_scope", "The openid scope is required.")
        if (request.codeChallenge != null && request.codeChallengeMethod != "S256") {
            return error("invalid_request", "Only the S256 code challenge method is supported.")
        }
        return AuthorizationCheck.Valid(app, request, scopes intersect SUPPORTED_SCOPES)
    }

    companion object {
        val SUPPORTED_SCOPES = setOf("openid", "profile", "email", "groups")
    }
}

class Authorize(
    private val claims: ClaimsBuilder,
    private val codes: AuthorizationCodes,
) {
    operator fun invoke(
        profile: Profile,
        check: AuthorizationCheck.Valid,
    ): AuthorizationOutcome {
        claims.accessOf(profile, check.app) ?: return AuthorizationOutcome.Denied(check.app)
        val code =
            codes.issue(
                CodeGrantData(
                    check.app.id,
                    profile.id,
                    check.request.redirectUri,
                    check.scopes,
                    check.request.nonce,
                    check.request.codeChallenge,
                ),
            )
        return AuthorizationOutcome.Granted(check.request.redirectUri, code, check.request.state)
    }
}

class ExchangeCode(
    private val appRepo: AppRepo,
    private val profileRepo: ProfileRepo,
    private val claims: ClaimsBuilder,
    private val codes: AuthorizationCodes,
    private val tokenRepo: AccessTokenRepo,
    private val signer: TokenSigner,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        clientId: String,
        clientSecret: String?,
        code: String,
        redirectUri: String,
        codeVerifier: String?,
        issuer: String,
    ): TokenSet {
        val app = appRepo.findByClientId(clientId) ?: throw OAuthException("invalid_client", "Unknown client.")
        if (clientSecret == null ||
            !MessageDigest.isEqual(hashToken(clientSecret).toByteArray(), app.secretHash.toByteArray())
        ) {
            throw OAuthException("invalid_client", "The client secret is wrong.")
        }
        val grant = codes.consume(code) ?: throw OAuthException("invalid_grant", "The code is invalid or expired.")
        if (grant.appId != app.id || grant.redirectUri != redirectUri) {
            throw OAuthException("invalid_grant", "The code was issued for another client or redirect URL.")
        }
        val challenge = grant.codeChallenge
        if (challenge != null &&
            (codeVerifier == null || !MessageDigest.isEqual(s256(codeVerifier).toByteArray(), challenge.toByteArray()))
        ) {
            throw OAuthException("invalid_grant", "The code verifier does not match.")
        }
        val profile = profileRepo.findById(grant.profileId) ?: throw OAuthException("invalid_grant", "The profile no longer exists.")
        if (claims.accessOf(profile, app) == null) throw OAuthException("invalid_grant", "The profile has no access to this app.")
        val now = clock.now()
        tokenRepo.deleteExpired(now)
        val accessToken = randomSecret()
        tokenRepo.save(AccessToken(hashToken(accessToken), profile.id, app.id, grant.scopes, now + TOKEN_LIFETIME))
        val idToken =
            signer.sign(
                IdTokenRequest(
                    issuer = issuer,
                    audience = app.clientId,
                    claims = claims.claims(profile, app, grant.scopes, issuer),
                    nonce = grant.nonce,
                    issuedAt = now,
                    expires = now + TOKEN_LIFETIME,
                ),
            )
        return TokenSet(accessToken, idToken, TOKEN_LIFETIME.inWholeSeconds, grant.scopes.sorted().joinToString(" "))
    }

    companion object {
        val TOKEN_LIFETIME: Duration = 1.hours
    }
}

class GetUserInfo(
    private val tokenRepo: AccessTokenRepo,
    private val appRepo: AppRepo,
    private val profileRepo: ProfileRepo,
    private val claims: ClaimsBuilder,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        accessToken: String,
        issuer: String,
    ): IdentityClaims {
        val token = tokenRepo.find(hashToken(accessToken)) ?: throw OAuthException("invalid_token", "The access token is invalid.")
        if (token.expires <= clock.now()) throw OAuthException("invalid_token", "The access token has expired.")
        val app = appRepo.findById(token.appId) ?: throw OAuthException("invalid_token", "The app no longer exists.")
        val profile = profileRepo.findById(token.profileId) ?: throw OAuthException("invalid_token", "The profile no longer exists.")
        if (claims.accessOf(profile, app) == null) throw OAuthException("invalid_token", "The profile has no access to this app.")
        return claims.claims(profile, app, token.scopes, issuer)
    }
}
