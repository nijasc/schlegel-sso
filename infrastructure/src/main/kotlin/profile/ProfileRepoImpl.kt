package dev.nilsschlegel.sso.infrastructure.profile

import dev.nilsschlegel.sso.domain.profile.Permission
import dev.nilsschlegel.sso.domain.profile.Profile
import dev.nilsschlegel.sso.domain.profile.ProfileId
import dev.nilsschlegel.sso.domain.profile.ProfileRepo
import org.jetbrains.exposed.v1.core.EnumerationNameColumnType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.datetime.timestamp
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.time.Clock

object Profiles : Table("profiles") {
    val id = uuid("id")
    val name = varchar("name", Profile.MAX_NAME_LENGTH).uniqueIndex()
    val avatarUrl = text("avatar_url").nullable()
    val email = varchar("email", Profile.MAX_EMAIL_LENGTH).uniqueIndex()
    val permissions = array("permissions", EnumerationNameColumnType(Permission::class, 32))
    val administrator = bool("administrator").default(false)
    val passwordHash = text("password_hash").nullable()
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_At")

    override val primaryKey: PrimaryKey = PrimaryKey(id)
}

class ProfileRepoImpl : ProfileRepo {
    override fun findAll(): List<Profile> = transaction {
        Profiles.selectAll().map { it.toProfile() }
    }

    override fun findById(id: ProfileId): Profile? = transaction { Profiles.selectAll().where { Profiles.id eq id.value }.singleOrNull()?.toProfile() }

    override fun save(profile: Profile): Profile = transaction {
        return@transaction Profiles.insertReturning {
            it[id] = profile.id.value
            it[name] = profile.name
            it[avatarUrl] = profile.avatarUrl
            it[email] = profile.email
            it[permissions] = profile.permissions
            it[administrator] = profile.administrator
            it[passwordHash] = profile.passwordHash
            it[createdAt] = profile.createdAt
            it[updatedAt] = Clock.System.now()
        }.single().toProfile()
    }

    override fun delete(id: ProfileId) {
        transaction {
            Profiles.deleteWhere {
                Profiles.id eq id.value
            }
        }
    }

    override fun count(): Long = transaction { Profiles.selectAll().count() }
}

private fun ResultRow.toProfile(): Profile = Profile(
    id = ProfileId(this[Profiles.id]),
    name = this[Profiles.name],
    avatarUrl = this[Profiles.avatarUrl],
    email = this[Profiles.email],
    permissions = this[Profiles.permissions],
    passwordHash = this[Profiles.passwordHash],
    createdAt = this[Profiles.createdAt],
    updatedAt = this[Profiles.updatedAt],
    administrator = this[Profiles.administrator]
)
