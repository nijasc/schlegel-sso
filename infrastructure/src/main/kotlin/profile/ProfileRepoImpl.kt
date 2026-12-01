package dev.nilsschlegel.sso.infrastructure.profile

import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.profile.GroupId
import dev.nilsschlegel.sso.domain.profile.Permission
import dev.nilsschlegel.sso.domain.profile.Profile
import dev.nilsschlegel.sso.domain.profile.ProfileId
import dev.nilsschlegel.sso.domain.profile.ProfileRepo
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.datetime.timestamp
import kotlin.time.Clock
import kotlin.uuid.Uuid

object Profiles: Table("profiles") {
    val id = uuid("id")
    val name = varchar("name", Profile.MAX_NAME_LENGTH)
    val avatarUrl = text("avatar_url").nullable()
    val email = varchar("email", Profile.MAX_EMAIL_LENGTH)
    val permissions = array<Permission>("permissions")
    val groups = array<GroupId>("groups")
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_At")
}

class ProfileRepoImpl : ProfileRepo {
    val profiles: MutableList<Profile> = mutableListOf(
        Profile(
            id = ProfileId(Uuid.parse("a6ec8951-c8b3-43c6-91d4-a7a1bbb2d02d")),
            name = "Nils",
            "https://external-content.duckduckgo.com/iu/?u=https%3A%2F%2Fi.pinimg.com%2Foriginals%2F6e%2F59%2F95%2F6e599501252c23bcf02658617b29c894.jpg%3Fnii%3Dt&f=1&nofb=1&ipt=e0415033b25c93a867862917199c9cd7b71364940c1c2cc5e0878c06894600d7&ipo=images",
            email = "me@nilsschlegel.dev",
            createdAt = Clock.System.now(),
            updatedAt = Clock.System.now(),
            groups = emptyList(),
            permissions = emptyList(),
        ),
        Profile(
            id = ProfileId(Uuid.parse("79cd826a-a3fb-4b73-b40d-7ba6d75549d5")),
            name = "Celine",
            avatarUrl = "https://external-content.duckduckgo.com/iu/?u=https%3A%2F%2Ftse3.mm.bing.net%2Fth%2Fid%2FOIP.dF_HN-4S6X1L_nyAb9S6NwHaHa%3Fr%3D0%26pid%3DApi&f=1&ipt=d7328277f606e86bf2eb8f977d9897424bf5f4901cac8465ec6c48a1ca36c005&ipo=images",
            email = "celine15rojko@gmail.com",
            createdAt = Clock.System.now(),
            updatedAt = Clock.System.now(),
            groups = emptyList(),
            permissions = emptyList(),
        ),
        Profile(
            id = ProfileId(Uuid.parse("c15a13d7-c1ed-4579-b074-dbe945e48f36")),
            name = "Enya",
            avatarUrl = "https://external-content.duckduckgo.com/iu/?u=https%3A%2F%2Ftse4.mm.bing.net%2Fth%2Fid%2FOIP.jX2scGnqpELZAcVWHFdvjAHaHa%3Fr%3D0%26pid%3DApi&f=1&ipt=72cc649d4fba9627aec4dd9d8295ff618320457f577b6a50da84dd9da73017d4&ipo=images",
            email = "enya@schlegeli.ch",
            createdAt = Clock.System.now(),
            updatedAt = Clock.System.now(),
            groups = emptyList(),
            permissions = emptyList(),
        ),
        Profile(
            id = ProfileId(Uuid.parse("bf2d6376-4d9c-42eb-b0f7-aff858d6c50f")),
            name = "Timo",
            avatarUrl = null,
            email = "timo@schlegeli.ch",
            createdAt = Clock.System.now(),
            updatedAt = Clock.System.now(),
            groups = emptyList(),
            permissions = emptyList(),
        )
    )

    override fun findAll(): List<Profile> = profiles

    override fun findById(id: ProfileId): Profile? = profiles.find { it.id == id }

    override fun save(profile: Profile): Profile {
        profiles.add(profile)
        return profile
    }

    override fun update(
        id: ProfileId, profile: Profile
    ): Profile {
        val found = findById(id) ?: throw DomainException.NotFound("Profile ${id.value} not found")
        val updated = found.copy(
            id = id,
            name = profile.name,
            avatarUrl = profile.avatarUrl,
            email = profile.email,
            createdAt = profile.createdAt,
            updatedAt = profile.updatedAt,
            groups = profile.groups,
            permissions = profile.permissions
        )
        profiles.remove(found)
        profiles.add(updated)
        return updated
    }

    override fun delete(id: ProfileId) {
        profiles.removeIf { it.id == id }
    }
}
