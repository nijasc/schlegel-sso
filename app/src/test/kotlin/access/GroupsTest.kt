package dev.nilsschlegel.sso.app.access

import dev.nilsschlegel.sso.app.FakeGroupRepo
import dev.nilsschlegel.sso.app.FakeProfileRepo
import dev.nilsschlegel.sso.app.testProfile
import dev.nilsschlegel.sso.domain.DomainException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class GroupsTest {
    private val profiles = FakeProfileRepo()
    private val groups = FakeGroupRepo()
    private val listGroups = ListGroups(groups)
    private val createGroup = CreateGroup(groups)
    private val updateGroup = UpdateGroup(groups, profiles)
    private val deleteGroup = DeleteGroup(groups)

    private val admin = profiles.add(testProfile("Root", administrator = true))
    private val user = profiles.add(testProfile("Alice"))

    @Test
    fun `group administration needs an administrator`() {
        val group = groups.add("Staff")
        assertFailsWith<DomainException.Forbidden> { listGroups(user) }
        assertFailsWith<DomainException.Forbidden> { createGroup(user, "Hackers") }
        assertFailsWith<DomainException.Forbidden> { updateGroup(user, group.id.value, "Staff", setOf(user.id.value)) }
        assertFailsWith<DomainException.Forbidden> { deleteGroup(user, group.id.value) }
        assertEquals(listOf(group), groups.findAll())
    }

    @Test
    fun `a new group has a trimmed name and no members`() {
        val group = createGroup(admin, "  Family  ")
        assertEquals("Family", group.name)
        assertTrue(group.members.isEmpty())
        assertEquals(group, groups.findById(group.id))
    }

    @Test
    fun `group names must be unique ignoring case`() {
        createGroup(admin, "Family")
        assertFailsWith<DomainException.Conflict> { createGroup(admin, " FAMILY ") }
        assertEquals(1, groups.findAll().size)
    }

    @Test
    fun `group names need one to sixty four characters`() {
        assertFailsWith<DomainException.Invalid> { createGroup(admin, "") }
        assertFailsWith<DomainException.Invalid> { createGroup(admin, "   ") }
        assertFailsWith<DomainException.Invalid> { createGroup(admin, "g".repeat(65)) }
        assertEquals("g", createGroup(admin, "g").name)
        assertEquals("g".repeat(64), createGroup(admin, "g".repeat(64)).name)
    }

    @Test
    fun `groups are listed by name ignoring case`() {
        groups.add("zeta")
        groups.add("Alpha")
        groups.add("beta")
        assertEquals(listOf("Alpha", "beta", "zeta"), listGroups(admin).map { it.name })
    }

    @Test
    fun `updating a group renames it and sets its members`() {
        val group = groups.add("Staff", admin.id)
        val updated = updateGroup(admin, group.id.value, " Team ", setOf(user.id.value, admin.id.value))
        assertEquals("Team", updated.name)
        assertEquals(setOf(user.id, admin.id), updated.members)
        assertEquals(updated, groups.findById(group.id))
    }

    @Test
    fun `updating a group may keep its own name in another case`() {
        val group = groups.add("Staff")
        assertEquals("STAFF", updateGroup(admin, group.id.value, "STAFF", emptySet()).name)
    }

    @Test
    fun `updating a group to another group name is a conflict`() {
        groups.add("Family")
        val group = groups.add("Staff")
        assertFailsWith<DomainException.Conflict> { updateGroup(admin, group.id.value, "family", emptySet()) }
    }

    @Test
    fun `group members must be known profiles`() {
        val group = groups.add("Staff", admin.id)
        assertFailsWith<DomainException.NotFound> { updateGroup(admin, group.id.value, "Staff", setOf(user.id.value, Uuid.random())) }
        assertEquals(setOf(admin.id), groups.findById(group.id)!!.members)
    }

    @Test
    fun `updating a group can remove every member`() {
        val group = groups.add("Staff", admin.id, user.id)
        assertTrue(updateGroup(admin, group.id.value, "Staff", emptySet()).members.isEmpty())
    }

    @Test
    fun `updating an unknown group is not found`() {
        assertFailsWith<DomainException.NotFound> { updateGroup(admin, Uuid.random(), "Staff", emptySet()) }
    }

    @Test
    fun `deleting a group removes it`() {
        val group = groups.add("Staff")
        deleteGroup(admin, group.id.value)
        assertNull(groups.findById(group.id))
        assertFailsWith<DomainException.NotFound> { deleteGroup(admin, group.id.value) }
    }
}
