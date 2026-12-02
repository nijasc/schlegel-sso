package dev.nilsschlegel.sso.app.access

import dev.nilsschlegel.sso.app.FakeAppRepo
import dev.nilsschlegel.sso.app.FakeGrantRepo
import dev.nilsschlegel.sso.app.FakeGroupRepo
import dev.nilsschlegel.sso.app.TestClock
import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.testProfile
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.access.AppId
import dev.nilsschlegel.sso.domain.access.Grant
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class AppsTest {
    private val clock = TestClock()
    private val apps = FakeAppRepo()
    private val groups = FakeGroupRepo()
    private val grants = FakeGrantRepo()
    private val listApps = ListApps(apps)
    private val createApp = CreateApp(apps, clock)
    private val updateApp = UpdateApp(apps, grants)
    private val rotateSecret = RotateAppSecret(apps)
    private val deleteApp = DeleteApp(apps)
    private val listGrants = ListGrants(groups, grants)
    private val setGrant = SetGrant(groups, apps, grants)

    private val admin = testProfile("Root", administrator = true)
    private val user = testProfile("Alice")
    private val redirect = listOf("https://wiki.example.com/callback")

    private fun wiki() = createApp(admin, "Wiki", redirect, listOf("read", "write", "admin")).app

    @Test
    fun `app administration needs an administrator`() {
        val app = wiki()
        val group = groups.add("Staff")
        assertFailsWith<DomainException.Forbidden> { listApps(user) }
        assertFailsWith<DomainException.Forbidden> { createApp(user, "Evil", redirect, emptyList()) }
        assertFailsWith<DomainException.Forbidden> { updateApp(user, app.id.value, "Evil", redirect, emptyList()) }
        assertFailsWith<DomainException.Forbidden> { rotateSecret(user, app.id.value) }
        assertFailsWith<DomainException.Forbidden> { deleteApp(user, app.id.value) }
        assertFailsWith<DomainException.Forbidden> { listGrants(user, group.id.value) }
        assertFailsWith<DomainException.Forbidden> { setGrant(user, group.id.value, app.id.value, true, emptySet()) }
        assertEquals(listOf(app), apps.findAll())
        assertTrue(grants.grants.isEmpty())
    }

    @Test
    fun `a new app stores only the hash of its secret`() {
        val created = createApp(admin, " Wiki ", redirect, listOf(" Read ", "write", "read"))
        val app = created.app
        assertEquals("Wiki", app.name)
        assertEquals(hashToken(created.secret), app.secretHash)
        assertNotEquals(created.secret, app.secretHash)
        assertFalse(app.toString().contains(created.secret))
        assertEquals(32, Base64.getUrlDecoder().decode(created.secret).size)
        assertEquals(redirect, app.redirectUris)
        assertEquals(listOf("read", "write"), app.permissions)
        assertEquals(clock.now, app.createdAt)
        assertEquals(app, apps.findById(app.id))
    }

    @Test
    fun `listed apps never carry the secret`() {
        val created = createApp(admin, "Wiki", redirect, emptyList())
        val listed = listApps(admin).single()
        assertEquals(hashToken(created.secret), listed.secretHash)
        assertFalse(listed.toString().contains(created.secret))
    }

    @Test
    fun `the client id is a slug of the name with a short random suffix`() {
        val clientId = createApp(admin, "My Cool App!", redirect, emptyList()).app.clientId
        assertTrue(Regex("^my-cool-app-[a-z0-9]{1,5}$").matches(clientId), clientId)
    }

    @Test
    fun `client ids are lower case url safe and differ per app`() {
        val ids = List(30) { createApp(admin, "Ünïcode Ñame 2", redirect, emptyList()).app.clientId }
        ids.forEach { assertTrue(Regex("^[a-z0-9-]+$").matches(it), it) }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `a name without letters or digits still gets a client id`() {
        val clientId = createApp(admin, "!!!", redirect, emptyList()).app.clientId
        assertTrue(Regex("^app-[a-z0-9]{1,5}$").matches(clientId), clientId)
    }

    @Test
    fun `the slug part of a client id is at most 32 characters`() {
        assertTrue(clientIdFor("a".repeat(64)).startsWith("a".repeat(32) + "-"))
        assertTrue(clientIdFor("a".repeat(64)).length <= 38)
    }

    @Test
    fun `an app needs a valid name redirect urls and permissions`() {
        assertFailsWith<DomainException.Invalid> { createApp(admin, " ", redirect, emptyList()) }
        assertFailsWith<DomainException.Invalid> { createApp(admin, "Wiki", emptyList(), emptyList()) }
        assertFailsWith<DomainException.Invalid> { createApp(admin, "Wiki", listOf("http://wiki.example.com/cb"), emptyList()) }
        assertFailsWith<DomainException.Invalid> { createApp(admin, "Wiki", redirect, listOf("has space")) }
        assertTrue(apps.apps.isEmpty())
    }

    @Test
    fun `rotating the secret replaces the stored hash`() {
        val created = createApp(admin, "Wiki", redirect, emptyList())
        val rotated = rotateSecret(admin, created.app.id.value)
        assertNotEquals(created.secret, rotated.secret)
        assertEquals(hashToken(rotated.secret), rotated.app.secretHash)
        assertEquals(hashToken(rotated.secret), apps.findById(created.app.id)!!.secretHash)
        assertNotEquals(hashToken(created.secret), apps.findById(created.app.id)!!.secretHash)
        assertEquals(created.app.clientId, rotated.app.clientId)
    }

    @Test
    fun `rotating the secret of an unknown app is not found`() {
        assertFailsWith<DomainException.NotFound> { rotateSecret(admin, Uuid.random()) }
    }

    @Test
    fun `updating an app changes name redirects and permissions but not the client id`() {
        val app = wiki()
        val updated =
            updateApp(admin, app.id.value, " Wiki 2 ", listOf("https://wiki2.example.com/cb", "http://localhost:3000/cb"), listOf("read"))
        assertEquals("Wiki 2", updated.name)
        assertEquals(listOf("https://wiki2.example.com/cb", "http://localhost:3000/cb"), updated.redirectUris)
        assertEquals(listOf("read"), updated.permissions)
        assertEquals(app.clientId, updated.clientId)
        assertEquals(app.secretHash, updated.secretHash)
        assertEquals(updated, apps.findById(app.id))
    }

    @Test
    fun `updating an app strips removed permissions from grants`() {
        val app = wiki()
        val staff = groups.add("Staff")
        val readers = groups.add("Readers")
        grants.set(Grant(staff.id, app.id, setOf("read", "write", "admin")))
        grants.set(Grant(readers.id, app.id, setOf("read")))
        grants.sets = 0
        updateApp(admin, app.id.value, "Wiki", redirect, listOf("read", "comment"))
        assertEquals(setOf("read"), grants.grants[staff.id to app.id]!!.permissions)
        assertEquals(setOf("read"), grants.grants[readers.id to app.id]!!.permissions)
        assertEquals(1, grants.sets)
    }

    @Test
    fun `removing every permission keeps the grant as plain access`() {
        val app = wiki()
        val staff = groups.add("Staff")
        grants.set(Grant(staff.id, app.id, setOf("read")))
        updateApp(admin, app.id.value, "Wiki", redirect, emptyList())
        assertEquals(emptySet(), grants.grants[staff.id to app.id]!!.permissions)
    }

    @Test
    fun `updating an app leaves grants of other apps alone`() {
        val app = wiki()
        val other = createApp(admin, "Blog", redirect, listOf("write")).app
        val staff = groups.add("Staff")
        grants.set(Grant(staff.id, other.id, setOf("write")))
        updateApp(admin, app.id.value, "Wiki", redirect, emptyList())
        assertEquals(setOf("write"), grants.grants[staff.id to other.id]!!.permissions)
    }

    @Test
    fun `an invalid update changes nothing`() {
        val app = wiki()
        assertFailsWith<DomainException.Invalid> { updateApp(admin, app.id.value, "Wiki", listOf("ftp://x.example.com"), emptyList()) }
        assertEquals(app, apps.findById(app.id))
        assertFailsWith<DomainException.NotFound> { updateApp(admin, Uuid.random(), "Wiki", redirect, emptyList()) }
    }

    @Test
    fun `deleting an app removes it`() {
        val app = wiki()
        deleteApp(admin, app.id.value)
        assertNull(apps.findById(app.id))
        assertFailsWith<DomainException.NotFound> { deleteApp(admin, app.id.value) }
    }

    @Test
    fun `a grant gives a group access with known permissions`() {
        val app = wiki()
        val staff = groups.add("Staff")
        setGrant(admin, staff.id.value, app.id.value, true, setOf("read", "write"))
        assertEquals(listOf(Grant(staff.id, app.id, setOf("read", "write"))), listGrants(admin, staff.id.value))
    }

    @Test
    fun `a grant without permissions still gives access`() {
        val app = wiki()
        val staff = groups.add("Staff")
        setGrant(admin, staff.id.value, app.id.value, true, emptySet())
        assertEquals(emptySet(), grants.grants[staff.id to app.id]!!.permissions)
    }

    @Test
    fun `a grant with an unknown permission is rejected`() {
        val app = wiki()
        val staff = groups.add("Staff")
        assertFailsWith<DomainException.Invalid> { setGrant(admin, staff.id.value, app.id.value, true, setOf("read", "delete")) }
        assertTrue(grants.grants.isEmpty())
    }

    @Test
    fun `revoking access removes the grant`() {
        val app = wiki()
        val staff = groups.add("Staff")
        setGrant(admin, staff.id.value, app.id.value, true, setOf("read"))
        setGrant(admin, staff.id.value, app.id.value, false, setOf("unknown"))
        assertTrue(grants.grants.isEmpty())
    }

    @Test
    fun `grants need a known group and app`() {
        val app = wiki()
        val staff = groups.add("Staff")
        assertFailsWith<DomainException.NotFound> { setGrant(admin, Uuid.random(), app.id.value, true, emptySet()) }
        assertFailsWith<DomainException.NotFound> { setGrant(admin, staff.id.value, Uuid.random(), true, emptySet()) }
        assertFailsWith<DomainException.NotFound> { listGrants(admin, Uuid.random()) }
    }

    @Test
    fun `grants are listed per group`() {
        val app = wiki()
        val staff = groups.add("Staff")
        val other = groups.add("Other")
        grants.set(Grant(other.id, app.id, setOf("read")))
        assertTrue(listGrants(admin, staff.id.value).isEmpty())
        assertEquals(AppId(app.id.value), listGrants(admin, other.id.value).single().appId)
    }

    @Test
    fun `a slug cut at a dash never leaves a double dash`() {
        val id = clientIdFor("a".repeat(31) + " b")
        assertFalse("--" in id)
        assertTrue(Regex("^a{31}-[a-z0-9]{5}$").matches(id))
    }

    @Test
    fun `the random suffix always has five characters`() {
        repeat(200) { assertTrue(Regex("-[a-z0-9]{5}$").containsMatchIn(clientIdFor("App"))) }
    }
}
