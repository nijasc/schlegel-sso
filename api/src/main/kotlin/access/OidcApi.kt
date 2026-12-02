package dev.nilsschlegel.sso.api.access

import dev.nilsschlegel.sso.api.ProfileSessions
import dev.nilsschlegel.sso.api.RelyingParties
import dev.nilsschlegel.sso.app.access.AuthorizationCheck
import dev.nilsschlegel.sso.app.access.AuthorizationOutcome
import dev.nilsschlegel.sso.app.access.AuthorizationRequest
import dev.nilsschlegel.sso.app.access.Authorize
import dev.nilsschlegel.sso.app.access.CheckAuthorization
import dev.nilsschlegel.sso.app.access.ExchangeCode
import dev.nilsschlegel.sso.app.access.GetUserInfo
import dev.nilsschlegel.sso.app.access.OAuthException
import dev.nilsschlegel.sso.domain.access.IdentityClaims
import dev.nilsschlegel.sso.domain.access.TokenSigner
import io.ktor.http.CacheControl
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.encodeURLParameter
import io.ktor.http.formUrlEncode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.header
import io.ktor.server.request.receiveParameters
import io.ktor.server.request.uri
import io.ktor.server.response.cacheControl
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.Base64

const val DISCOVERY_PATH = "/.well-known/openid-configuration"
const val OAUTH_RATE_LIMIT = "oauth"

class OidcFeature(
    val checkAuthorization: CheckAuthorization,
    val authorize: Authorize,
    val exchangeCode: ExchangeCode,
    val getUserInfo: GetUserInfo,
    val signer: TokenSigner,
)

private fun stringArray(values: Collection<String>) = JsonArray(values.map(::JsonPrimitive))

fun IdentityClaims.toJson(): JsonObject =
    buildJsonObject {
        put("sub", subject)
        put("name", name)
        put("preferred_username", name)
        email?.let {
            put("email", it)
            put("email_verified", true)
        }
        picture?.let { put("picture", it) }
        put("groups", stringArray(groups))
        put("roles", stringArray(roles))
    }

private suspend fun ApplicationCall.oauthError(
    status: HttpStatusCode,
    error: String,
    description: String,
) {
    response.cacheControl(CacheControl.NoStore(null))
    respond(
        status,
        buildJsonObject {
            put("error", error)
            put("error_description", description)
        },
    )
}

private fun redirectWith(
    uri: String,
    parameters: Map<String, String?>,
): String =
    URLBuilder(uri)
        .apply { parameters.forEach { (name, value) -> if (value != null) this.parameters.append(name, value) } }
        .buildString()

private fun clientCredentials(
    call: ApplicationCall,
    form: io.ktor.http.Parameters,
): Pair<String?, String?> {
    val basic = call.request.header(HttpHeaders.Authorization)?.takeIf { it.startsWith("Basic ", ignoreCase = true) }
    if (basic != null) {
        val decoded = runCatching { Base64.getDecoder().decode(basic.substring(6).trim()).decodeToString() }.getOrNull()
        if (decoded != null && ':' in decoded) {
            val id = java.net.URLDecoder.decode(decoded.substringBefore(':'), Charsets.UTF_8)
            val secret = java.net.URLDecoder.decode(decoded.substringAfter(':'), Charsets.UTF_8)
            return id to secret
        }
    }
    return form["client_id"] to form["client_secret"]
}

fun Route.oidcRoutes(
    sessions: ProfileSessions,
    relyingParties: RelyingParties,
    feature: OidcFeature,
) {
    get(DISCOVERY_PATH) {
        val issuer = relyingParties.of(call).origin
        call.respond(
            buildJsonObject {
                put("issuer", issuer)
                put("authorization_endpoint", "$issuer/oauth/authorize")
                put("token_endpoint", "$issuer/oauth/token")
                put("userinfo_endpoint", "$issuer/oauth/userinfo")
                put("jwks_uri", "$issuer/oauth/jwks")
                putJsonArray("response_types_supported") { add(JsonPrimitive("code")) }
                putJsonArray("grant_types_supported") { add(JsonPrimitive("authorization_code")) }
                putJsonArray("subject_types_supported") { add(JsonPrimitive("public")) }
                putJsonArray("id_token_signing_alg_values_supported") { add(JsonPrimitive("RS256")) }
                put("scopes_supported", stringArray(CheckAuthorization.SUPPORTED_SCOPES.sorted()))
                put("token_endpoint_auth_methods_supported", stringArray(listOf("client_secret_basic", "client_secret_post")))
                put(
                    "claims_supported",
                    stringArray(listOf("sub", "name", "preferred_username", "email", "email_verified", "picture", "groups", "roles")),
                )
                putJsonArray("code_challenge_methods_supported") { add(JsonPrimitive("S256")) }
            },
        )
    }
    route("/oauth") {
        get("/jwks") {
            call.respond(
                buildJsonObject {
                    put(
                        "keys",
                        JsonArray(
                            feature.signer.publicKeys().map { key ->
                                JsonObject(key.mapValues { JsonPrimitive(it.value) })
                            },
                        ),
                    )
                },
            )
        }
        get("/authorize") {
            val parameters = call.request.queryParameters
            val request =
                AuthorizationRequest(
                    clientId = parameters["client_id"].orEmpty(),
                    redirectUri = parameters["redirect_uri"].orEmpty(),
                    responseType = parameters["response_type"].orEmpty(),
                    scope = parameters["scope"].orEmpty(),
                    state = parameters["state"],
                    nonce = parameters["nonce"],
                    codeChallenge = parameters["code_challenge"],
                    codeChallengeMethod = parameters["code_challenge_method"],
                )
            when (val check = feature.checkAuthorization(request)) {
                is AuthorizationCheck.Rejected -> call.respondRedirect("/denied?reason=${check.message.encodeURLParameter()}")
                is AuthorizationCheck.RedirectError ->
                    call.respondRedirect(
                        redirectWith(
                            check.redirectUri,
                            mapOf(
                                "error" to check.error,
                                "error_description" to check.description,
                                "state" to check.state,
                            ),
                        ),
                    )
                is AuthorizationCheck.Valid -> {
                    val next = call.request.uri.encodeURLParameter()
                    val profile = sessions.signedIn(call)?.profile
                    when {
                        profile == null -> call.respondRedirect("/?next=$next")
                        !profile.setupComplete -> call.respondRedirect("/setup?next=$next")
                        else ->
                            when (val outcome = feature.authorize(profile, check)) {
                                is AuthorizationOutcome.Denied ->
                                    call.respondRedirect(
                                        "/denied?" +
                                            listOfNotNull("app" to outcome.app.name, outcome.app.imageUrl()?.let { "image" to it })
                                                .formUrlEncode(),
                                    )
                                is AuthorizationOutcome.Granted ->
                                    call.respondRedirect(
                                        redirectWith(
                                            outcome.redirectUri,
                                            mapOf(
                                                "code" to outcome.code,
                                                "state" to outcome.state,
                                            ),
                                        ),
                                    )
                            }
                    }
                }
            }
        }
        rateLimit(RateLimitName(OAUTH_RATE_LIMIT)) {
            post("/token") {
                val form = call.receiveParameters()
                if (form["grant_type"] != "authorization_code") {
                    return@post call.oauthError(
                        HttpStatusCode.BadRequest,
                        "unsupported_grant_type",
                        "Only authorization_code is supported.",
                    )
                }
                val (clientId, clientSecret) = clientCredentials(call, form)
                try {
                    val tokens =
                        feature.exchangeCode(
                            clientId = clientId.orEmpty(),
                            clientSecret = clientSecret,
                            code = form["code"].orEmpty(),
                            redirectUri = form["redirect_uri"].orEmpty(),
                            codeVerifier = form["code_verifier"],
                            issuer = relyingParties.of(call).origin,
                        )
                    call.response.cacheControl(CacheControl.NoStore(null))
                    call.respond(
                        buildJsonObject {
                            put("access_token", tokens.accessToken)
                            put("token_type", "Bearer")
                            put("expires_in", tokens.expiresIn)
                            put("id_token", tokens.idToken)
                            put("scope", tokens.scope)
                        },
                    )
                } catch (e: OAuthException) {
                    val status = if (e.error == "invalid_client") HttpStatusCode.Unauthorized else HttpStatusCode.BadRequest
                    call.oauthError(status, e.error, e.message)
                }
            }
            route("/userinfo") {
                val handler: suspend ApplicationCall.() -> Unit = {
                    val token =
                        request
                            .header(HttpHeaders.Authorization)
                            ?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
                            ?.substring(7)
                            ?.trim()
                    if (token == null) {
                        response.header(HttpHeaders.WWWAuthenticate, "Bearer")
                        oauthError(HttpStatusCode.Unauthorized, "invalid_token", "A bearer token is required.")
                    } else {
                        try {
                            response.cacheControl(CacheControl.NoStore(null))
                            respond(feature.getUserInfo(token, relyingParties.of(this).origin).toJson())
                        } catch (e: OAuthException) {
                            response.header(HttpHeaders.WWWAuthenticate, "Bearer error=\"${e.error}\"")
                            oauthError(HttpStatusCode.Unauthorized, e.error, e.message)
                        }
                    }
                }
                get { handler(call) }
                post { handler(call) }
            }
        }
    }
}
