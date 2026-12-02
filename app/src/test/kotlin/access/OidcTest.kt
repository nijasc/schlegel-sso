package dev.nilsschlegel.sso.app.access

import dev.nilsschlegel.sso.app.FakeAccessTokenRepo
import dev.nilsschlegel.sso.app.FakeAppRepo
import dev.nilsschlegel.sso.app.FakeGrantRepo
import dev.nilsschlegel.sso.app.FakeGroupRepo
import dev.nilsschlegel.sso.app.FakeProfileRepo
import dev.nilsschlegel.sso.app.FakeTokenSigner
import dev.nilsschlegel.sso.app.TestClock
import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.testProfile
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.access.AccessToken
import dev.nilsschlegel.sso.domain.access.App
import dev.nilsschlegel.sso.domain.access.AppId
import dev.nilsschlegel.sso.domain.access.AppPermission
import dev.nilsschlegel.sso.domain.access.Grant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

class OidcTest {
    private val clock = TestClock()
    private val profiles = FakeProfileRepo()
    private val apps = FakeAppRepo()
    private val groups = FakeGroupRepo()
    private val grants = FakeGrantRepo()
    private val tokens = FakeAccessTokenRepo()
    private val signer = FakeTokenSigner()
    private val claims = ClaimsBuilder(groups, grants)
    private val codes = AuthorizationCodes(clock = clock)
    private val check = CheckAuthorization(apps)
    private val authorize = Authorize(claims, codes)
    private val exchange = ExchangeCode(apps, profiles, claims, codes, tokens, signer, clock)
    private val userInfo = GetUserInfo(tokens, apps, profiles, claims, clock)

    private val issuer = "https://sso.example.com"
    private val redirect = "https://wiki.example.com/callback"
    private val secret = "wiki-secret"
    private val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
    private val challenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"

    private val wiki =
        apps.save(
            App(
                id = AppId(Uuid.random()),
                name = "Wiki",
                clientId = "wiki-ab12c",
                secretHash = hashToken(secret),
                redirectUris = listOf(redirect, "http://localhost:3000/cb"),
                launchUrl = "https://wiki.example.com/",
                imageKey = null,
                createdAt = clock.now,
            ),
        )
    private val blog =
        apps.save(
            App(
                id = AppId(Uuid.random()),
                name = "Blog",
                clientId = "blog-xy9zz",
                secretHash = hashToken("blog-secret"),
                redirectUris = listOf("https://blog.example.com/cb"),
                launchUrl = null,
                imageKey = null,
                createdAt = clock.now,
            ),
        )
    private val alice = profiles.add(testProfile("Alice", email = "alice@example.com", avatarKey = "avatars/a/AbCdEf"))
    private val bob = profiles.add(testProfile("Bob"))
    private val staff = groups.add("Staff", alice.id)
    private val editors = groups.add("Editors", alice.id)
    private val outsiders = groups.add("Outsiders", bob.id)

    init {
        grants.set(Grant(staff.id, wiki.id, setOf(AppPermission.USER)))
        grants.set(Grant(editors.id, wiki.id, setOf(AppPermission.ADMIN)))
        grants.set(Grant(outsiders.id, blog.id, setOf(AppPermission.USER)))
    }

    private fun request(
        clientId: String = wiki.clientId,
        redirectUri: String = redirect,
        responseType: String = "code",
        scope: String = "openid profile email",
        state: String? = "state-1",
        nonce: String? = "nonce-1",
        codeChallenge: String? = challenge,
        codeChallengeMethod: String? = "S256",
    ) = AuthorizationRequest(clientId, redirectUri, responseType, scope, state, nonce, codeChallenge, codeChallengeMethod)

    private fun valid(request: AuthorizationRequest = request()) = assertIs<AuthorizationCheck.Valid>(check(request))

    private fun code(
        request: AuthorizationRequest = request(),
        profile: Profile = alice,
    ): String = assertIs<AuthorizationOutcome.Granted>(authorize(profile, valid(request))).code

    private fun redeem(
        code: String,
        clientId: String = wiki.clientId,
        clientSecret: String? = secret,
        redirectUri: String = redirect,
        codeVerifier: String? = verifier,
    ) = exchange(clientId, clientSecret, code, redirectUri, codeVerifier, issuer)

    private fun oauthError(block: () -> Unit): String = assertFailsWith<OAuthException> { block() }.error

    @Test
    fun `the s256 helper matches the rfc 7636 example`() {
        assertEquals(challenge, s256(verifier))
    }

    @Test
    fun `an unknown client is rejected without redirect`() {
        assertIs<AuthorizationCheck.Rejected>(check(request(clientId = "unknown")))
    }

    @Test
    fun `a redirect uri outside the registered list is rejected without redirect`() {
        assertIs<AuthorizationCheck.Rejected>(check(request(redirectUri = "https://evil.example.com/callback")))
        assertIs<AuthorizationCheck.Rejected>(check(request(redirectUri = "$redirect/")))
        assertIs<AuthorizationCheck.Rejected>(check(request(redirectUri = "$redirect?x=1")))
    }

    @Test
    fun `every registered redirect uri is accepted`() {
        assertEquals("http://localhost:3000/cb", valid(request(redirectUri = "http://localhost:3000/cb")).request.redirectUri)
    }

    @Test
    fun `a response type other than code redirects with an error and the state`() {
        val error = assertIs<AuthorizationCheck.RedirectError>(check(request(responseType = "token")))
        assertEquals("unsupported_response_type", error.error)
        assertEquals(redirect, error.redirectUri)
        assertEquals("state-1", error.state)
    }

    @Test
    fun `a request without the openid scope redirects with invalid scope`() {
        val error = assertIs<AuthorizationCheck.RedirectError>(check(request(scope = "profile email", state = null)))
        assertEquals("invalid_scope", error.error)
        assertNull(error.state)
    }

    @Test
    fun `a code challenge method other than S256 redirects with invalid request`() {
        val plain = assertIs<AuthorizationCheck.RedirectError>(check(request(codeChallengeMethod = "plain")))
        assertEquals("invalid_request", plain.error)
        assertEquals("state-1", plain.state)
        val missing = assertIs<AuthorizationCheck.RedirectError>(check(request(codeChallengeMethod = null)))
        assertEquals("invalid_request", missing.error)
    }

    @Test
    fun `a request without pkce is valid`() {
        valid(request(codeChallenge = null, codeChallengeMethod = null))
    }

    @Test
    fun `requested scopes are reduced to the supported ones`() {
        val checked = valid(request(scope = "  openid   email offline_access groups  admin "))
        assertEquals(setOf("openid", "email", "groups"), checked.scopes)
        assertEquals(wiki, checked.app)
    }

    @Test
    fun `authorization is denied without a group grant`() {
        val outcome = assertIs<AuthorizationOutcome.Denied>(authorize(bob, valid()))
        assertEquals(wiki, outcome.app)
    }

    @Test
    fun `authorization grants a code for the redirect and state`() {
        val outcome = assertIs<AuthorizationOutcome.Granted>(authorize(alice, valid()))
        assertEquals(redirect, outcome.redirectUri)
        assertEquals("state-1", outcome.state)
        assertTrue(outcome.code.length >= 43)
    }

    @Test
    fun `a grant with no permissions still authorizes`() {
        val noRoles = groups.add("NoRoles", bob.id)
        grants.set(Grant(noRoles.id, wiki.id, emptySet()))
        assertIs<AuthorizationOutcome.Granted>(authorize(bob, valid()))
    }

    @Test
    fun `exchanging a code issues tokens and signs an id token`() {
        val tokenSet = redeem(code())
        assertEquals("id-token-1", tokenSet.idToken)
        assertEquals(3600, tokenSet.expiresIn)
        assertEquals("email openid profile", tokenSet.scope)
        val stored = tokens.find(hashToken(tokenSet.accessToken))!!
        assertEquals(alice.id, stored.profileId)
        assertEquals(wiki.id, stored.appId)
        assertEquals(setOf("openid", "profile", "email"), stored.scopes)
        assertEquals(clock.now + 1.hours, stored.expires)
        val signed = signer.requests.single()
        assertEquals(issuer, signed.issuer)
        assertEquals(wiki.clientId, signed.audience)
        assertEquals("nonce-1", signed.nonce)
        assertEquals(clock.now, signed.issuedAt)
        assertEquals(clock.now + 1.hours, signed.expires)
        assertEquals(alice.id.value.toString(), signed.claims.subject)
        assertEquals("Alice", signed.claims.name)
        assertEquals("alice@example.com", signed.claims.email)
        assertEquals("$issuer/api/profiles/${alice.id.value}/avatar?v=AbCdEf", signed.claims.picture)
        assertEquals(listOf("Editors", "Staff"), signed.claims.groups)
        assertEquals(listOf("admin", "user"), signed.claims.roles)
    }

    @Test
    fun `the e-mail is only shared with the email scope`() {
        redeem(code(request(scope = "openid profile")))
        assertNull(
            signer.requests
                .single()
                .claims.email,
        )
    }

    @Test
    fun `a missing nonce stays missing`() {
        redeem(code(request(nonce = null)))
        assertNull(signer.requests.single().nonce)
    }

    @Test
    fun `a profile without avatar has no picture`() {
        val carol = profiles.add(testProfile("Carol"))
        groups.save(staff.copy(members = staff.members + carol.id))
        redeem(code(profile = carol))
        assertNull(
            signer.requests
                .single()
                .claims.picture,
        )
        assertEquals(
            listOf("user"),
            signer.requests
                .single()
                .claims.roles,
        )
    }

    @Test
    fun `roles are the union of group permissions limited to the app`() {
        val carol = profiles.add(testProfile("Carol"))
        val admins = groups.add("Admins", carol.id)
        groups.save(staff.copy(members = staff.members + carol.id))
        grants.set(Grant(admins.id, wiki.id, setOf(AppPermission.ADMIN, AppPermission.USER)))
        grants.set(Grant(outsiders.id, blog.id, setOf(AppPermission.ADMIN)))
        assertEquals(setOf(AppPermission.USER, AppPermission.ADMIN), claims.accessOf(carol, wiki))
        assertNull(claims.accessOf(carol, blog))
        redeem(code(profile = carol))
        assertEquals(
            listOf("admin", "user"),
            signer.requests
                .single()
                .claims.roles,
        )
    }

    @Test
    fun `claims list the roles as claim names`() {
        assertEquals(listOf("admin", "user"), claims.claims(alice, wiki, setOf("openid"), issuer).roles)
        assertEquals(listOf("user"), claims.claims(bob, blog, setOf("openid"), issuer).roles)
        assertEquals(emptyList(), claims.claims(bob, wiki, setOf("openid"), issuer).roles)
    }

    @Test
    fun `an admin only grant gives only the admin role`() {
        val carol = profiles.add(testProfile("Carol"))
        groups.save(editors.copy(members = editors.members + carol.id))
        assertEquals(setOf(AppPermission.ADMIN), claims.accessOf(carol, wiki))
        redeem(code(profile = carol))
        assertEquals(
            listOf("admin"),
            signer.requests
                .single()
                .claims.roles,
        )
    }

    @Test
    fun `a grant without permissions gives access but no roles`() {
        val noRoles = groups.add("NoRoles", bob.id)
        grants.set(Grant(noRoles.id, wiki.id, emptySet()))
        assertEquals(emptySet(), claims.accessOf(bob, wiki))
        redeem(code(profile = bob))
        assertEquals(
            emptyList(),
            signer.requests
                .single()
                .claims.roles,
        )
    }

    @Test
    fun `access is null without any grant for the app`() {
        assertNull(claims.accessOf(bob, wiki))
        assertEquals(setOf(AppPermission.USER), claims.accessOf(bob, blog))
    }

    @Test
    fun `an unknown client cannot exchange a code`() {
        val code = code()
        assertEquals("invalid_client", oauthError { redeem(code, clientId = "unknown") })
    }

    @Test
    fun `a wrong or missing client secret cannot exchange a code`() {
        val code = code()
        assertEquals("invalid_client", oauthError { redeem(code, clientSecret = "wrong") })
        assertEquals("invalid_client", oauthError { redeem(code, clientSecret = null) })
        assertEquals("invalid_client", oauthError { redeem(code, clientSecret = "") })
        redeem(code)
    }

    @Test
    fun `a code redeemed by another client is invalid and burned`() {
        val code = code()
        assertEquals("invalid_grant", oauthError { redeem(code, clientId = blog.clientId, clientSecret = "blog-secret") })
        assertEquals("invalid_grant", oauthError { redeem(code) })
    }

    @Test
    fun `a code redeemed with another redirect uri is invalid and burned`() {
        val code = code()
        assertEquals("invalid_grant", oauthError { redeem(code, redirectUri = "http://localhost:3000/cb") })
        assertEquals("invalid_grant", oauthError { redeem(code) })
        assertTrue(tokens.tokens.isEmpty())
    }

    @Test
    fun `a code cannot be replayed`() {
        val code = code()
        redeem(code)
        assertEquals("invalid_grant", oauthError { redeem(code) })
        assertEquals(1, tokens.tokens.size)
    }

    @Test
    fun `an unknown code is invalid`() {
        assertEquals("invalid_grant", oauthError { redeem("made-up") })
    }

    @Test
    fun `a code expires after a minute`() {
        val fresh = code()
        clock.advance(59.seconds)
        redeem(fresh)
        val stale = code()
        clock.advance(1.minutes)
        assertEquals("invalid_grant", oauthError { redeem(stale) })
    }

    @Test
    fun `a code lifetime can be configured`() {
        val shortCodes = AuthorizationCodes(lifetime = 5.seconds, clock = clock)
        val shortAuthorize = Authorize(claims, shortCodes)
        val shortExchange = ExchangeCode(apps, profiles, claims, shortCodes, tokens, signer, clock)
        val code = assertIs<AuthorizationOutcome.Granted>(shortAuthorize(alice, valid())).code
        clock.advance(5.seconds)
        assertEquals("invalid_grant", oauthError { shortExchange(wiki.clientId, secret, code, redirect, verifier, issuer) })
    }

    @Test
    fun `pkce needs the matching code verifier`() {
        assertEquals("invalid_grant", oauthError { redeem(code(), codeVerifier = null) })
        assertEquals("invalid_grant", oauthError { redeem(code(), codeVerifier = "wrong-verifier") })
        assertEquals("invalid_grant", oauthError { redeem(code(), codeVerifier = challenge) })
        redeem(code(), codeVerifier = verifier)
    }

    @Test
    fun `a code without pkce ignores the verifier`() {
        val noPkce = request(codeChallenge = null, codeChallengeMethod = null)
        redeem(code(noPkce), codeVerifier = null)
        redeem(code(noPkce), codeVerifier = "anything")
        assertEquals(2, tokens.tokens.size)
    }

    @Test
    fun `access revoked between authorize and exchange stops the exchange`() {
        val code = code()
        grants.remove(staff.id, wiki.id)
        grants.remove(editors.id, wiki.id)
        assertEquals("invalid_grant", oauthError { redeem(code) })
        assertTrue(tokens.tokens.isEmpty())
        assertTrue(signer.requests.isEmpty())
    }

    @Test
    fun `leaving the granted groups between authorize and exchange stops the exchange`() {
        val code = code()
        groups.save(staff.copy(members = emptySet()))
        groups.save(editors.copy(members = emptySet()))
        assertEquals("invalid_grant", oauthError { redeem(code) })
    }

    @Test
    fun `a profile deleted between authorize and exchange stops the exchange`() {
        val code = code()
        profiles.delete(alice.id)
        assertEquals("invalid_grant", oauthError { redeem(code) })
    }

    @Test
    fun `exchanging a code removes expired access tokens`() {
        tokens.save(AccessToken("old", bob.id, blog.id, setOf("openid"), clock.now))
        redeem(code())
        assertNull(tokens.find("old"))
    }

    @Test
    fun `user info returns the claims for a valid access token`() {
        val tokenSet = redeem(code(request(scope = "openid")))
        clock.advance(59.minutes)
        val info = userInfo(tokenSet.accessToken, issuer)
        assertEquals(alice.id.value.toString(), info.subject)
        assertNull(info.email)
        assertEquals(listOf("admin", "user"), info.roles)
        assertEquals(listOf("Editors", "Staff"), info.groups)
    }

    @Test
    fun `user info shares the e-mail with the email scope`() {
        val tokenSet = redeem(code())
        assertEquals("alice@example.com", userInfo(tokenSet.accessToken, issuer).email)
    }

    @Test
    fun `user info rejects an unknown token`() {
        assertEquals("invalid_token", oauthError { userInfo("unknown", issuer) })
    }

    @Test
    fun `user info rejects an expired token`() {
        val tokenSet = redeem(code())
        clock.advance(1.hours)
        assertEquals("invalid_token", oauthError { userInfo(tokenSet.accessToken, issuer) })
    }

    @Test
    fun `user info rejects a token after access was revoked`() {
        val tokenSet = redeem(code())
        grants.remove(staff.id, wiki.id)
        userInfo(tokenSet.accessToken, issuer)
        grants.remove(editors.id, wiki.id)
        assertEquals("invalid_token", oauthError { userInfo(tokenSet.accessToken, issuer) })
    }

    @Test
    fun `user info rejects a token of a deleted app or profile`() {
        val first = redeem(code())
        val second = redeem(code())
        profiles.delete(alice.id)
        assertEquals("invalid_token", oauthError { userInfo(first.accessToken, issuer) })
        apps.delete(wiki.id)
        assertEquals("invalid_token", oauthError { userInfo(second.accessToken, issuer) })
    }

    @Test
    fun `user info reflects role changes immediately`() {
        val tokenSet = redeem(code())
        grants.set(Grant(editors.id, wiki.id, emptySet()))
        assertEquals(listOf("user"), userInfo(tokenSet.accessToken, issuer).roles)
        grants.set(Grant(staff.id, wiki.id, setOf(AppPermission.ADMIN)))
        assertEquals(listOf("admin"), userInfo(tokenSet.accessToken, issuer).roles)
        grants.set(Grant(staff.id, wiki.id, setOf(AppPermission.ADMIN, AppPermission.USER)))
        assertEquals(listOf("admin", "user"), userInfo(tokenSet.accessToken, issuer).roles)
    }
}
