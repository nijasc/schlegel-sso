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
            "https://imgs.search.brave.com/wqpTa64Mp7d_LaVbTyyb1UiKQ47ieoGT9Ptx33L-0UI/rs:fit:500:0:1:0/g:ce/aHR0cHM6Ly9zd2Vl/dHBmcC5jb20vd3At/Y29udGVudC91cGxv/YWRzLzIwMjYvMDkv/Q2F0LVBmcC1CbGFj/ay0zLndlYnA",
            email = "me@nilsschlegel.dev",
            createdAt = Clock.System.now(),
            updatedAt = Clock.System.now(),
            groups = emptyList(),
            permissions = emptyList(),
        ),
        Profile(
            id = ProfileId(Uuid.parse("79cd826a-a3fb-4b73-b40d-7ba6d75549d5")),
            name = "Celine",
            avatarUrl = "https://imgs.search.brave.com/Dv3KqVeFey2FafzB8w7YAo5w-p4OKr5U6BDxUug9nYo/rs:fit:500:0:1:0/g:ce/aHR0cHM6Ly9waG90/b3N3aXNoLm9yZy93/cC1jb250ZW50L3Vw/bG9hZHMvY2F0LXBm/cC1icm93bi0xLmpw/Zw",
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
