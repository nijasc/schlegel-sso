package dev.nilsschlegel.sso.domain.access

import dev.nilsschlegel.sso.domain.DomainException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlin.uuid.Uuid

class AppTest {
    @Test
    fun `https redirect urls are accepted`() {
        assertEquals(
            listOf("https://wiki.example.com/callback", "https://wiki.example.com:8443/cb?x=1"),
            App.validRedirectUris(listOf("https://wiki.example.com/callback", "https://wiki.example.com:8443/cb?x=1")),
        )
    }

    @Test
    fun `plain http is only accepted for localhost`() {
        assertEquals(
            listOf("http://localhost:3000/cb", "http://127.0.0.1/cb"),
            App.validRedirectUris(listOf("http://localhost:3000/cb", "http://127.0.0.1/cb")),
        )
        assertFailsWith<DomainException.Invalid> { App.validRedirectUris(listOf("http://wiki.example.com/cb")) }
        assertFailsWith<DomainException.Invalid> { App.validRedirectUris(listOf("http://localhost.example.com/cb")) }
    }

    @Test
    fun `redirect urls with a fragment are rejected`() {
        assertFailsWith<DomainException.Invalid> { App.validRedirectUris(listOf("https://wiki.example.com/cb#top")) }
        assertFailsWith<DomainException.Invalid> { App.validRedirectUris(listOf("https://wiki.example.com/cb#")) }
    }

    @Test
    fun `redirect urls need a known scheme and a host`() {
        listOf(
            "wiki.example.com/cb",
            "/callback",
            "ftp://wiki.example.com/cb",
            "javascript:alert(1)",
            "com.example.app:/callback",
            "https:///cb",
            "https://wiki example.com/cb",
            "file:///etc/passwd",
        ).forEach {
            assertFailsWith<DomainException.Invalid>(it) { App.validRedirectUris(listOf(it)) }
        }
    }

    @Test
    fun `one bad redirect url rejects the whole list`() {
        assertFailsWith<DomainException.Invalid> {
            App.validRedirectUris(listOf("https://wiki.example.com/cb", "http://evil.example.com/cb"))
        }
    }

    @Test
    fun `redirect urls are trimmed deduplicated and blanks dropped`() {
        assertEquals(
            listOf("https://a.example.com/cb", "https://b.example.com/cb"),
            App.validRedirectUris(listOf(" https://a.example.com/cb ", "", "   ", "https://a.example.com/cb", "https://b.example.com/cb")),
        )
    }

    @Test
    fun `an app needs at least one redirect url`() {
        assertFailsWith<DomainException.Invalid> { App.validRedirectUris(emptyList()) }
        assertFailsWith<DomainException.Invalid> { App.validRedirectUris(listOf(" ", "")) }
    }

    @Test
    fun `a missing or blank launch url means none`() {
        assertNull(App.validLaunchUrl(null))
        assertNull(App.validLaunchUrl(""))
        assertNull(App.validLaunchUrl("   "))
    }

    @Test
    fun `launch urls are trimmed`() {
        assertEquals("https://wiki.example.com/", App.validLaunchUrl("  https://wiki.example.com/ "))
    }

    @Test
    fun `launch urls use https or http for localhost`() {
        assertEquals("https://wiki.example.com:8443/home?x=1", App.validLaunchUrl("https://wiki.example.com:8443/home?x=1"))
        assertEquals("http://localhost:3000", App.validLaunchUrl("http://localhost:3000"))
        assertEquals("http://127.0.0.1/app", App.validLaunchUrl("http://127.0.0.1/app"))
        assertFailsWith<DomainException.Invalid> { App.validLaunchUrl("http://wiki.example.com") }
        assertFailsWith<DomainException.Invalid> { App.validLaunchUrl("http://localhost.example.com") }
    }

    @Test
    fun `launch urls may carry a fragment`() {
        assertEquals("https://wiki.example.com/#/dashboard", App.validLaunchUrl("https://wiki.example.com/#/dashboard"))
        assertEquals("https://wiki.example.com/#", App.validLaunchUrl("https://wiki.example.com/#"))
    }

    @Test
    fun `launch urls need a known scheme and a host`() {
        listOf(
            "wiki.example.com",
            "/home",
            "ftp://wiki.example.com",
            "javascript:alert(1)",
            "data:text/html,hi",
            "https:///home",
            "https://wiki example.com",
            "file:///etc/passwd",
        ).forEach {
            assertFailsWith<DomainException.Invalid>(it) { App.validLaunchUrl(it) }
        }
    }

    @Test
    fun `app permissions use their lower case name as claim`() {
        assertEquals("user", AppPermission.USER.claim)
        assertEquals("admin", AppPermission.ADMIN.claim)
        assertEquals(setOf(AppPermission.USER, AppPermission.ADMIN), AppPermission.entries.toSet())
    }

    @Test
    fun `app names need one to sixty four characters`() {
        assertEquals("Wiki", App.validName("  Wiki "))
        assertEquals("W", App.validName("W"))
        assertFailsWith<DomainException.Invalid> { App.validName("  ") }
        assertFailsWith<DomainException.Invalid> { App.validName("w".repeat(65)) }
    }

    @Test
    fun `an app never prints its secret hash`() {
        val app =
            App(
                id = AppId(Uuid.random()),
                name = "Wiki",
                clientId = "wiki-abc",
                secretHash = "deadbeefsecret",
                redirectUris = listOf("https://wiki.example.com/cb"),
                launchUrl = null,
                imageKey = null,
                createdAt = Instant.fromEpochSeconds(0),
            )
        assertEquals("App(wiki-abc)", app.toString())
        assertFalse(app.toString().contains("deadbeef"))
    }

    @Test
    fun `group names are trimmed and need one to sixty four characters`() {
        assertEquals("Staff", Group.validName(" Staff "))
        assertEquals("g".repeat(64), Group.validName("g".repeat(64)))
        assertFailsWith<DomainException.Invalid> { Group.validName("") }
        assertFailsWith<DomainException.Invalid> { Group.validName("  \t ") }
        assertFailsWith<DomainException.Invalid> { Group.validName("g".repeat(65)) }
    }
}
