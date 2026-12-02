package dev.nilsschlegel.sso.app.access

import dev.nilsschlegel.sso.app.FakeAppRepo
import dev.nilsschlegel.sso.app.FakeGrantRepo
import dev.nilsschlegel.sso.app.FakeGroupRepo
import dev.nilsschlegel.sso.app.FakeImageStore
import dev.nilsschlegel.sso.app.JPEG_BYTES
import dev.nilsschlegel.sso.app.PNG_BYTES
import dev.nilsschlegel.sso.app.TestClock
import dev.nilsschlegel.sso.app.WEBP_BYTES
import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.testApp
import dev.nilsschlegel.sso.app.testProfile
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.Image
import dev.nilsschlegel.sso.domain.access.AppId
import dev.nilsschlegel.sso.domain.access.AppPermission
import dev.nilsschlegel.sso.domain.access.Grant
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class AppsTest {
    private val clock = TestClock()
    private val apps = FakeAppRepo()
    private val groups = FakeGroupRepo()
    private val grants = FakeGrantRepo()
    private val images = FakeImageStore()
    private val claims = ClaimsBuilder(groups, grants)
    private val listApps = ListApps(apps)
    private val createApp = CreateApp(apps, clock)
    private val updateApp = UpdateApp(apps)
    private val rotateSecret = RotateAppSecret(apps)
    private val deleteApp = DeleteApp(apps, images)
    private val setImage = SetAppImage(apps, images)
    private val removeImage = RemoveAppImage(apps, images)
    private val getImage = GetAppImage(apps, images)
    private val listLaunchable = ListLaunchableApps(apps, claims)
    private val listGrants = ListGrants(groups, grants)
    private val setGrant = SetGrant(groups, apps, grants)

    private val admin = testProfile("Root", administrator = true)
    private val user = testProfile("Alice")
    private val redirect = listOf("https://wiki.example.com/callback")
    private val launch = "https://wiki.example.com/"

    private fun wiki() = createApp(admin, "Wiki", redirect, launch).app

    @Test
    fun `app administration needs an administrator`() {
        val app = wiki()
        val group = groups.add("Staff")
        assertFailsWith<DomainException.Forbidden> { listApps(user) }
        assertFailsWith<DomainException.Forbidden> { createApp(user, "Evil", redirect, null) }
        assertFailsWith<DomainException.Forbidden> { updateApp(user, app.id.value, "Evil", redirect, null) }
        assertFailsWith<DomainException.Forbidden> { rotateSecret(user, app.id.value) }
        assertFailsWith<DomainException.Forbidden> { deleteApp(user, app.id.value) }
        assertFailsWith<DomainException.Forbidden> { setImage(user, app.id.value, PNG_BYTES) }
        assertFailsWith<DomainException.Forbidden> { removeImage(user, app.id.value) }
        assertFailsWith<DomainException.Forbidden> { listGrants(user, group.id.value) }
        assertFailsWith<DomainException.Forbidden> { setGrant(user, group.id.value, app.id.value, true, emptySet()) }
        assertEquals(listOf(app), apps.findAll())
        assertTrue(grants.grants.isEmpty())
        assertTrue(images.images.isEmpty())
    }

    @Test
    fun `a new app stores only the hash of its secret`() {
        val created = createApp(admin, " Wiki ", redirect, " $launch ")
        val app = created.app
        assertEquals("Wiki", app.name)
        assertEquals(hashToken(created.secret), app.secretHash)
        assertNotEquals(created.secret, app.secretHash)
        assertFalse(app.toString().contains(created.secret))
        assertEquals(32, Base64.getUrlDecoder().decode(created.secret).size)
        assertEquals(redirect, app.redirectUris)
        assertEquals(launch, app.launchUrl)
        assertNull(app.imageKey)
        assertEquals(clock.now, app.createdAt)
        assertEquals(app, apps.findById(app.id))
    }

    @Test
    fun `an app without launch url is not launchable`() {
        assertNull(createApp(admin, "Wiki", redirect, null).app.launchUrl)
        assertNull(createApp(admin, "Blog", redirect, "  ").app.launchUrl)
    }

    @Test
    fun `listed apps never carry the secret`() {
        val created = createApp(admin, "Wiki", redirect, null)
        val listed = listApps(admin).single()
        assertEquals(hashToken(created.secret), listed.secretHash)
        assertFalse(listed.toString().contains(created.secret))
    }

    @Test
    fun `apps are listed by name ignoring case`() {
        createApp(admin, "wiki", redirect, null)
        createApp(admin, "Blog", redirect, null)
        createApp(admin, "chat", redirect, null)
        assertEquals(listOf("Blog", "chat", "wiki"), listApps(admin).map { it.name })
    }

    @Test
    fun `the client id is a slug of the name with a short random suffix`() {
        val clientId = createApp(admin, "My Cool App!", redirect, null).app.clientId
        assertTrue(Regex("^my-cool-app-[a-z0-9]{5}$").matches(clientId), clientId)
    }

    @Test
    fun `client ids are lower case url safe and differ per app`() {
        val ids = List(30) { createApp(admin, "Ünïcode Ñame 2", redirect, null).app.clientId }
        ids.forEach { assertTrue(Regex("^[a-z0-9-]+$").matches(it), it) }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `a name without letters or digits still gets a client id`() {
        val clientId = createApp(admin, "!!!", redirect, null).app.clientId
        assertTrue(Regex("^app-[a-z0-9]{5}$").matches(clientId), clientId)
    }

    @Test
    fun `the slug part of a client id is at most 32 characters`() {
        assertTrue(clientIdFor("a".repeat(64)).startsWith("a".repeat(32) + "-"))
        assertEquals(38, clientIdFor("a".repeat(64)).length)
    }

    @Test
    fun `an app needs a valid name redirect urls and launch url`() {
        assertFailsWith<DomainException.Invalid> { createApp(admin, " ", redirect, null) }
        assertFailsWith<DomainException.Invalid> { createApp(admin, "Wiki", emptyList(), null) }
        assertFailsWith<DomainException.Invalid> { createApp(admin, "Wiki", listOf("http://wiki.example.com/cb"), null) }
        assertFailsWith<DomainException.Invalid> { createApp(admin, "Wiki", redirect, "http://wiki.example.com") }
        assertFailsWith<DomainException.Invalid> { createApp(admin, "Wiki", redirect, "javascript:alert(1)") }
        assertTrue(apps.apps.isEmpty())
    }

    @Test
    fun `rotating the secret replaces the stored hash`() {
        val created = createApp(admin, "Wiki", redirect, null)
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
    fun `updating an app changes name redirects and launch url but not the client id`() {
        val app = wiki()
        val updated =
            updateApp(
                admin,
                app.id.value,
                " Wiki 2 ",
                listOf("https://wiki2.example.com/cb", "http://localhost:3000/cb"),
                "https://wiki2.example.com/#/home",
            )
        assertEquals("Wiki 2", updated.name)
        assertEquals(listOf("https://wiki2.example.com/cb", "http://localhost:3000/cb"), updated.redirectUris)
        assertEquals("https://wiki2.example.com/#/home", updated.launchUrl)
        assertEquals(app.clientId, updated.clientId)
        assertEquals(app.secretHash, updated.secretHash)
        assertEquals(app.createdAt, updated.createdAt)
        assertEquals(updated, apps.findById(app.id))
    }

    @Test
    fun `updating an app can clear the launch url and keeps the image`() {
        val app = setImage(admin, wiki().id.value, PNG_BYTES)
        val updated = updateApp(admin, app.id.value, "Wiki", redirect, "")
        assertNull(updated.launchUrl)
        assertEquals(app.imageKey, updated.imageKey)
    }

    @Test
    fun `updating an app leaves its grants alone`() {
        val app = wiki()
        val staff = groups.add("Staff")
        grants.set(Grant(staff.id, app.id, setOf(AppPermission.ADMIN)))
        grants.sets = 0
        updateApp(admin, app.id.value, "Wiki", redirect, null)
        assertEquals(setOf(AppPermission.ADMIN), grants.grants[staff.id to app.id]!!.permissions)
        assertEquals(0, grants.sets)
    }

    @Test
    fun `an invalid update changes nothing`() {
        val app = wiki()
        assertFailsWith<DomainException.Invalid> { updateApp(admin, app.id.value, "Wiki", listOf("ftp://x.example.com"), null) }
        assertFailsWith<DomainException.Invalid> { updateApp(admin, app.id.value, "Wiki", redirect, "ftp://x.example.com") }
        assertEquals(app, apps.findById(app.id))
        assertFailsWith<DomainException.NotFound> { updateApp(admin, Uuid.random(), "Wiki", redirect, null) }
    }

    @Test
    fun `deleting an app removes it`() {
        val app = wiki()
        deleteApp(admin, app.id.value)
        assertNull(apps.findById(app.id))
        assertTrue(images.deleted.isEmpty())
        assertFailsWith<DomainException.NotFound> { deleteApp(admin, app.id.value) }
    }

    @Test
    fun `deleting an app deletes its image`() {
        val app = setImage(admin, wiki().id.value, PNG_BYTES)
        deleteApp(admin, app.id.value)
        assertNull(apps.findById(app.id))
        assertEquals(listOf(app.imageKey!!), images.deleted)
        assertTrue(images.images.isEmpty())
    }

    @Test
    fun `setting an image stores it under an app key`() {
        val app = wiki()
        val updated = setImage(admin, app.id.value, PNG_BYTES)
        val key = assertNotNull(updated.imageKey)
        assertTrue(key.startsWith("apps/${app.id.value}/"), key)
        assertEquals(16, key.substringAfterLast('/').length)
        val stored = assertNotNull(images.get(key))
        assertContentEquals(PNG_BYTES, stored.bytes)
        assertEquals("image/png", stored.contentType)
        assertEquals(updated, apps.findById(app.id))
        assertEquals(app.copy(imageKey = key), updated)
    }

    @Test
    fun `every content type is stored with its app image`() {
        val app = wiki()
        assertEquals("image/jpeg", images.get(setImage(admin, app.id.value, JPEG_BYTES).imageKey!!)!!.contentType)
        assertEquals("image/webp", images.get(setImage(admin, app.id.value, WEBP_BYTES).imageKey!!)!!.contentType)
    }

    @Test
    fun `replacing an app image deletes the old one`() {
        val app = wiki()
        val first = setImage(admin, app.id.value, PNG_BYTES)
        val second = setImage(admin, app.id.value, JPEG_BYTES)
        assertNotEquals(first.imageKey, second.imageKey)
        assertEquals(listOf(first.imageKey!!), images.deleted)
        assertNull(images.get(first.imageKey!!))
        assertNotNull(images.get(second.imageKey!!))
        assertEquals(second.imageKey, apps.findById(app.id)!!.imageKey)
    }

    @Test
    fun `app images must be png jpeg or webp of at most one megabyte`() {
        val app = wiki()
        assertFailsWith<DomainException.Invalid> { setImage(admin, app.id.value, "<svg></svg>".toByteArray()) }
        assertFailsWith<DomainException.Invalid> { setImage(admin, app.id.value, "GIF89a......".toByteArray()) }
        assertFailsWith<DomainException.Invalid> { setImage(admin, app.id.value, ByteArray(0)) }
        assertFailsWith<DomainException.Invalid> { setImage(admin, app.id.value, PNG_BYTES + ByteArray(Image.MAX_BYTES)) }
        assertTrue(images.images.isEmpty())
        assertNull(apps.findById(app.id)!!.imageKey)
    }

    @Test
    fun `a rejected image keeps the current one`() {
        val app = setImage(admin, wiki().id.value, PNG_BYTES)
        assertFailsWith<DomainException.Invalid> { setImage(admin, app.id.value, "text".toByteArray()) }
        assertEquals(app.imageKey, apps.findById(app.id)!!.imageKey)
        assertNotNull(images.get(app.imageKey!!))
        assertTrue(images.deleted.isEmpty())
    }

    @Test
    fun `setting an image of an unknown app is not found`() {
        assertFailsWith<DomainException.NotFound> { setImage(admin, Uuid.random(), PNG_BYTES) }
        assertTrue(images.images.isEmpty())
    }

    @Test
    fun `removing an app image clears the key and deletes the image`() {
        val app = setImage(admin, wiki().id.value, PNG_BYTES)
        val removed = removeImage(admin, app.id.value)
        assertNull(removed.imageKey)
        assertNull(apps.findById(app.id)!!.imageKey)
        assertEquals(listOf(app.imageKey!!), images.deleted)
        assertTrue(images.images.isEmpty())
    }

    @Test
    fun `removing a missing app image changes nothing`() {
        val app = wiki()
        assertSame(app, removeImage(admin, app.id.value))
        assertTrue(images.deleted.isEmpty())
        assertFailsWith<DomainException.NotFound> { removeImage(admin, Uuid.random()) }
    }

    @Test
    fun `an app image can be read by app id`() {
        val app = setImage(admin, wiki().id.value, WEBP_BYTES)
        val image = getImage(app.id.value)
        assertContentEquals(WEBP_BYTES, image.bytes)
        assertEquals("image/webp", image.contentType)
    }

    @Test
    fun `reading a missing app image is not found`() {
        val app = wiki()
        assertFailsWith<DomainException.NotFound> { getImage(app.id.value) }
        val dangling = apps.save(testApp("Blog", imageKey = "apps/gone/x"))
        assertFailsWith<DomainException.NotFound> { getImage(dangling.id.value) }
        assertFailsWith<DomainException.NotFound> { getImage(Uuid.random()) }
    }

    @Test
    fun `launchable apps need a launch url and group access and are sorted by name`() {
        val staff = groups.add("Staff", user.id)
        val wiki = apps.save(testApp("wiki", launchUrl = "https://wiki.example.com"))
        val blog = apps.save(testApp("Blog", launchUrl = "https://blog.example.com"))
        val chat = apps.save(testApp("chat", launchUrl = "https://chat.example.com"))
        val api = apps.save(testApp("Api"))
        val secret = apps.save(testApp("Admin", launchUrl = "https://admin.example.com"))
        grants.set(Grant(staff.id, wiki.id, emptySet()))
        grants.set(Grant(staff.id, blog.id, setOf(AppPermission.USER)))
        grants.set(Grant(staff.id, chat.id, setOf(AppPermission.ADMIN)))
        grants.set(Grant(staff.id, api.id, setOf(AppPermission.USER)))
        grants.set(Grant(groups.add("Admins").id, secret.id, setOf(AppPermission.ADMIN)))
        assertEquals(listOf(blog, chat, wiki), listLaunchable(user))
    }

    @Test
    fun `a profile without groups has nothing to launch`() {
        apps.save(testApp("Wiki", launchUrl = "https://wiki.example.com"))
        assertTrue(listLaunchable(user).isEmpty())
    }

    @Test
    fun `an administrator only launches apps granted to their groups`() {
        val app = apps.save(testApp("Wiki", launchUrl = "https://wiki.example.com"))
        assertTrue(listLaunchable(admin).isEmpty())
        grants.set(Grant(groups.add("Admins", admin.id).id, app.id, setOf(AppPermission.ADMIN)))
        assertEquals(listOf(app), listLaunchable(admin))
    }

    @Test
    fun `a grant gives a group access with permissions`() {
        val app = wiki()
        val staff = groups.add("Staff")
        setGrant(admin, staff.id.value, app.id.value, true, setOf(AppPermission.USER, AppPermission.ADMIN))
        assertEquals(
            listOf(Grant(staff.id, app.id, setOf(AppPermission.USER, AppPermission.ADMIN))),
            listGrants(admin, staff.id.value),
        )
    }

    @Test
    fun `a grant without permissions still gives access`() {
        val app = wiki()
        val staff = groups.add("Staff")
        setGrant(admin, staff.id.value, app.id.value, true, emptySet())
        assertEquals(emptySet(), grants.grants[staff.id to app.id]!!.permissions)
    }

    @Test
    fun `setting a grant again replaces its permissions`() {
        val app = wiki()
        val staff = groups.add("Staff")
        setGrant(admin, staff.id.value, app.id.value, true, setOf(AppPermission.ADMIN))
        setGrant(admin, staff.id.value, app.id.value, true, setOf(AppPermission.USER))
        assertEquals(setOf(AppPermission.USER), grants.grants[staff.id to app.id]!!.permissions)
        assertEquals(1, grants.grants.size)
    }

    @Test
    fun `revoking access removes the grant whatever permissions are passed`() {
        val app = wiki()
        val staff = groups.add("Staff")
        val other = groups.add("Other")
        setGrant(admin, staff.id.value, app.id.value, true, setOf(AppPermission.USER))
        setGrant(admin, other.id.value, app.id.value, true, setOf(AppPermission.USER))
        setGrant(admin, staff.id.value, app.id.value, false, setOf(AppPermission.ADMIN))
        assertNull(grants.grants[staff.id to app.id])
        assertNotNull(grants.grants[other.id to app.id])
    }

    @Test
    fun `revoking a missing grant changes nothing`() {
        val app = wiki()
        val staff = groups.add("Staff")
        setGrant(admin, staff.id.value, app.id.value, false, emptySet())
        assertTrue(grants.grants.isEmpty())
        assertEquals(0, grants.sets)
    }

    @Test
    fun `grants need a known group and app`() {
        val app = wiki()
        val staff = groups.add("Staff")
        assertFailsWith<DomainException.NotFound> { setGrant(admin, Uuid.random(), app.id.value, true, emptySet()) }
        assertFailsWith<DomainException.NotFound> { setGrant(admin, staff.id.value, Uuid.random(), true, emptySet()) }
        assertFailsWith<DomainException.NotFound> { setGrant(admin, staff.id.value, Uuid.random(), false, emptySet()) }
        assertFailsWith<DomainException.NotFound> { listGrants(admin, Uuid.random()) }
    }

    @Test
    fun `grants are listed per group`() {
        val app = wiki()
        val staff = groups.add("Staff")
        val other = groups.add("Other")
        grants.set(Grant(other.id, app.id, setOf(AppPermission.USER)))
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
        repeat(200) { assertTrue(Regex("^app-[a-z0-9]{5}$").matches(clientIdFor("App"))) }
    }
}
