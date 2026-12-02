package dev.nilsschlegel.sso.infrastructure.profile

import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.ProfileRepo
import dev.nilsschlegel.sso.infrastructure.Profiles
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.lowerCase
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update

class ProfileRepoImpl : ProfileRepo {
    override fun findAll(): List<Profile> = transaction { Profiles.selectAll().map { it.toProfile() } }

    override fun findById(id: ProfileId): Profile? =
        transaction {
            Profiles
                .selectAll()
                .where { Profiles.id eq id.value }
                .singleOrNull()
                ?.toProfile()
        }

    override fun findByName(name: String): Profile? =
        transaction {
            Profiles
                .selectAll()
                .where { Profiles.name.lowerCase() eq name.lowercase() }
                .firstOrNull()
                ?.toProfile()
        }

    override fun findByEmail(email: String): Profile? =
        transaction {
            Profiles
                .selectAll()
                .where { Profiles.email eq email.lowercase() }
                .singleOrNull()
                ?.toProfile()
        }

    override fun insert(profile: Profile): Profile =
        transaction {
            Profiles.insert {
                it[id] = profile.id.value
                it[createdAt] = profile.createdAt
                it.write(profile)
            }
            profile
        }

    override fun update(profile: Profile): Profile =
        transaction {
            Profiles.update({ Profiles.id eq profile.id.value }) { it.write(profile) }
            profile
        }

    override fun delete(id: ProfileId) {
        transaction { Profiles.deleteWhere { Profiles.id eq id.value } }
    }

    override fun count(): Long = transaction { Profiles.selectAll().count() }

    override fun countAdministrators(): Long = transaction { Profiles.selectAll().where { Profiles.administrator eq true }.count() }
}

private fun UpdateBuilder<*>.write(profile: Profile) {
    this[Profiles.name] = profile.name
    this[Profiles.email] = profile.email
    this[Profiles.avatarKey] = profile.avatarKey
    this[Profiles.passwordHash] = profile.passwordHash
    this[Profiles.administrator] = profile.administrator
    this[Profiles.setupComplete] = profile.setupComplete
    this[Profiles.updatedAt] = profile.updatedAt
}

private fun ResultRow.toProfile(): Profile =
    Profile(
        id = ProfileId(this[Profiles.id]),
        name = this[Profiles.name],
        email = this[Profiles.email],
        avatarKey = this[Profiles.avatarKey],
        passwordHash = this[Profiles.passwordHash],
        administrator = this[Profiles.administrator],
        setupComplete = this[Profiles.setupComplete],
        createdAt = this[Profiles.createdAt],
        updatedAt = this[Profiles.updatedAt],
    )
