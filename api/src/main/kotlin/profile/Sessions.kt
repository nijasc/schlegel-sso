package dev.nilsschlegel.sso.api.profile

import dev.nilsschlegel.sso.api.ApiException
import dev.nilsschlegel.sso.app.profile.EndSession
import dev.nilsschlegel.sso.app.profile.RefreshSession
import dev.nilsschlegel.sso.app.profile.RelyingParty
import dev.nilsschlegel.sso.app.profile.ResolveSession
import dev.nilsschlegel.sso.app.profile.SignedIn
import dev.nilsschlegel.sso.domain.profile.ProfileSession
import io.github.nijasc.ktor.svelte.CookieSameSite
import io.github.nijasc.ktor.svelte.SvelteConfig
import io.github.nijasc.ktor.svelte.clearCookie
import io.github.nijasc.ktor.svelte.currentUserChanged
import io.github.nijasc.ktor.svelte.readCookie
import io.github.nijasc.ktor.svelte.typedCookie
import io.github.nijasc.ktor.svelte.writeCookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.plugins.origin
import io.ktor.server.request.header
import io.ktor.server.request.host
import io.ktor.server.request.path
import io.ktor.util.AttributeKey
import kotlin.time.toJavaInstant

private const val SESSION_COOKIE = "sso_session"

private class Resolved(
    val signedIn: SignedIn?,
)

private val ResolvedKey = AttributeKey<Resolved>("SsoSignedIn")

class ProfileSessions(
    private val resolveSession: ResolveSession,
    private val refreshSession: RefreshSession,
    private val endSession: EndSession,
    secureCookie: Boolean,
) {
    private val cookie =
        typedCookie<String>(
            SESSION_COOKIE,
            maxAge = ProfileSession.TOKEN_LIFETIME,
            sameSite = CookieSameSite.Lax,
            secure = secureCookie,
            httpOnly = true,
        )

    fun signedIn(call: ApplicationCall): SignedIn? = resolve(call, refreshIfDue = false)

    fun refreshIfDue(call: ApplicationCall) {
        if (call.request.path().startsWith(API_PREFIX)) resolve(call, refreshIfDue = true)
    }

    private fun resolve(
        call: ApplicationCall,
        refreshIfDue: Boolean,
    ): SignedIn? {
        call.attributes.getOrNull(ResolvedKey)?.let { return it.signedIn }
        val signedIn = call.readCookie(cookie)?.let { resolveSession(it, refreshIfDue) }
        remember(call, signedIn)
        return signedIn
    }

    private fun remember(
        call: ApplicationCall,
        signedIn: SignedIn?,
    ) {
        signedIn?.newToken?.let { call.writeCookie(cookie, it) }
        call.attributes.put(ResolvedKey, Resolved(signedIn))
    }

    fun require(call: ApplicationCall): SignedIn = signedIn(call) ?: throw ApiException(HttpStatusCode.Unauthorized, "Sign in first.")

    fun start(
        call: ApplicationCall,
        token: String,
    ) {
        call.readCookie(cookie)?.let { endSession(it) }
        call.writeCookie(cookie, token)
        call.attributes.remove(ResolvedKey)
        call.currentUserChanged()
    }

    fun refresh(call: ApplicationCall) {
        val signedIn = signedIn(call) ?: return
        if (signedIn.newToken != null) return
        remember(call, refreshSession(signedIn))
    }

    fun end(call: ApplicationCall) {
        val token = call.readCookie(cookie) ?: return
        endSession(token)
        call.clearCookie(cookie)
        call.attributes.put(ResolvedKey, Resolved(null))
        call.currentUserChanged()
    }

    private companion object {
        const val API_PREFIX = "/api/"
    }
}

fun Application.refreshProfileSessions(sessions: ProfileSessions) {
    intercept(ApplicationCallPipeline.Plugins) { sessions.refreshIfDue(call) }
}

fun SvelteConfig.profileSessions(sessions: ProfileSessions) {
    loginPage = "/"
    currentUser<CurrentProfile>(
        sessionEnds = { sessions.signedIn(this)?.session?.tokenExpires?.toJavaInstant() },
        extendSession = { sessions.refresh(this) },
    ) { sessions.signedIn(this)?.profile?.toCurrent() }
}

class RelyingParties(
    publicUrl: String?,
) {
    private val fixed: RelyingParty? =
        publicUrl?.let { Url(it) }?.let { url -> RelyingParty(originOf(url.protocol, url.host, url.port), url.host) }

    fun of(call: ApplicationCall): RelyingParty {
        fixed?.let { return it }
        val host = call.request.host()
        val browserOrigin = call.request.header(HttpHeaders.Origin)?.let { runCatching { Url(it) }.getOrNull() }
        if (browserOrigin != null && browserOrigin.host == host) {
            return RelyingParty(originOf(browserOrigin.protocol, host, browserOrigin.port), host)
        }
        val point = call.request.origin
        return RelyingParty(originOf(URLProtocol.createOrDefault(point.scheme), host, point.serverPort), host)
    }

    private fun originOf(
        protocol: URLProtocol,
        host: String,
        port: Int,
    ): String = URLBuilder(protocol = protocol, host = host, port = port).buildString().trimEnd('/')
}
