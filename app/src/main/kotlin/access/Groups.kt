package dev.nilsschlegel.sso.app.access

import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.ProfileRepo
import dev.nilsschlegel.sso.domain.access.Group
import dev.nilsschlegel.sso.domain.access.GroupId
import dev.nilsschlegel.sso.domain.access.GroupRepo
import kotlin.uuid.Uuid

internal fun requireAdmin(actor: Profile) {
    if (!actor.administrator) throw DomainException.Forbidden("Only administrators can do this.")
}

internal fun GroupRepo.require(id: Uuid): Group =
    findById(GroupId(id)) ?: throw DomainException.NotFound("Could not find group with id: $id")

private fun GroupRepo.ensureNameFree(
    name: String,
    except: GroupId? = null,
) {
    val taken = findByName(name)
    if (taken != null && taken.id != except) throw DomainException.Conflict("A group named $name already exists.")
}

class ListGroups(
    private val groupRepo: GroupRepo,
) {
    operator fun invoke(actor: Profile): List<Group> {
        requireAdmin(actor)
        return groupRepo.findAll().sortedBy { it.name.lowercase() }
    }
}

class CreateGroup(
    private val groupRepo: GroupRepo,
) {
    operator fun invoke(
        actor: Profile,
        name: String,
    ): Group {
        requireAdmin(actor)
        val validName = Group.validName(name)
        groupRepo.ensureNameFree(validName)
        return groupRepo.save(Group(GroupId(Uuid.random()), validName, emptySet()))
    }
}

class UpdateGroup(
    private val groupRepo: GroupRepo,
    private val profileRepo: ProfileRepo,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
        name: String,
        members: Set<Uuid>,
    ): Group {
        requireAdmin(actor)
        val group = groupRepo.require(id)
        val validName = Group.validName(name)
        groupRepo.ensureNameFree(validName, group.id)
        val memberIds = members.map(::ProfileId).toSet()
        memberIds.forEach { member ->
            profileRepo.findById(member) ?: throw DomainException.NotFound("Could not find profile with id: ${member.value}")
        }
        return groupRepo.save(group.copy(name = validName, members = memberIds))
    }
}

class DeleteGroup(
    private val groupRepo: GroupRepo,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
    ) {
        requireAdmin(actor)
        groupRepo.delete(groupRepo.require(id).id)
    }
}
