package dev.nilsschlegel.sso.infrastructure.profile

import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.profile.Passkey
import dev.nilsschlegel.sso.domain.profile.PasskeyRepo
import dev.nilsschlegel.sso.domain.profile.ProfileSession
import dev.nilsschlegel.sso.domain.profile.SessionRepo
import dev.nilsschlegel.sso.infrastructure.Profiles
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.datetime.timestamp
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

object Sessions : Table("sessions") {
    val id = uuid("id")
    val profileId = reference("profile_id", Profiles.id, onDelete = ReferenceOption.CASCADE).index()
    val tokenHash = varchar("token_hash", 64).uniqueIndex()
    val tokenIssuedAt = timestamp("token_issued_at")
    val tokenExpiresAt = timestamp("token_expires_at")
    val previousTokenHash = varchar("previous_token_hash", 64).nullable().index()
    val previousTokenExpiresAt = timestamp("previous_token_expires_at").nullable()
    val signedInUntil = timestamp("signed_in_until")
    val createdAt = timestamp("created_at")

    override val primaryKey: PrimaryKey = PrimaryKey(id)
}

object Passkeys : Table("passkeys") {
    val credentialId = varchar("credential_id", 1024)
    val profileId = reference("profile_id", Profiles.id, onDelete = ReferenceOption.CASCADE).index()
    val credential = binary("credential")
    val signCount = long("sign_count").default(0)
    val createdAt = timestamp("created_at")

    override val primaryKey: PrimaryKey = PrimaryKey(credentialId)
}

class SessionRepoImpl : SessionRepo {
    override fun save(session: ProfileSession): ProfileSession =
        transaction {
            Sessions.insert {
                it[id] = session.id
                it[profileId] = session.profileId.value
                it[createdAt] = Clock.System.now()
                it.write(session)
            }
            session
        }

    override fun findByToken(
        tokenHash: String,
        now: Instant,
    ): ProfileSession? =
        transaction {
            Sessions
                .selectAll()
                .where {
                    (Sessions.tokenHash eq tokenHash) or
                        ((Sessions.previousTokenHash eq tokenHash) and (Sessions.previousTokenExpiresAt greater now))
                }.singleOrNull()
                ?.toSession()
        }

    override fun update(session: ProfileSession): ProfileSession =
        transaction {
            Sessions.update({ Sessions.id eq session.id }) { it.write(session) }
            session
        }

    override fun rotate(
        session: ProfileSession,
        expectedTokenHash: String,
    ): Boolean =
        transaction {
            Sessions.update({ (Sessions.id eq session.id) and (Sessions.tokenHash eq expectedTokenHash) }) { it.write(session) } == 1
        }

    override fun delete(id: Uuid) {
        transaction { Sessions.deleteWhere { Sessions.id eq id } }
    }

    override fun deleteByProfile(profileId: ProfileId) {
        transaction { Sessions.deleteWhere { Sessions.profileId eq profileId.value } }
    }

    override fun deleteExpired(now: Instant) {
        transaction { Sessions.deleteWhere { (Sessions.tokenExpiresAt lessEq now) or (Sessions.signedInUntil lessEq now) } }
    }
}

private fun UpdateBuilder<*>.write(session: ProfileSession) {
    this[Sessions.tokenHash] = session.tokenHash
    this[Sessions.tokenIssuedAt] = session.tokenIssued
    this[Sessions.tokenExpiresAt] = session.tokenExpires
    this[Sessions.previousTokenHash] = session.previousTokenHash
    this[Sessions.previousTokenExpiresAt] = session.previousTokenExpires
    this[Sessions.signedInUntil] = session.signedInUntil
}

class PasskeyRepoImpl : PasskeyRepo {
    override fun hasAny(profileId: ProfileId): Boolean =
        transaction {
            !Passkeys.selectAll().where { Passkeys.profileId eq profileId.value }.empty()
        }

    override fun findByProfile(profileId: ProfileId): List<Passkey> =
        transaction {
            Passkeys.selectAll().where { Passkeys.profileId eq profileId.value }.map { it.toPasskey() }
        }

    override fun find(credentialId: String): Passkey? =
        transaction {
            Passkeys
                .selectAll()
                .where { Passkeys.credentialId eq credentialId }
                .singleOrNull()
                ?.toPasskey()
        }

    override fun save(passkey: Passkey): Passkey =
        transaction {
            Passkeys.insert {
                it[credentialId] = passkey.credentialId
                it[profileId] = passkey.profileId.value
                it[credential] = passkey.credential
                it[signCount] = passkey.signCount
                it[createdAt] = passkey.createdAt
            }
            passkey
        }

    override fun updateSignCount(
        credentialId: String,
        signCount: Long,
    ) {
        transaction {
            Passkeys.update({ Passkeys.credentialId eq credentialId }) { it[Passkeys.signCount] = signCount }
        }
    }

    override fun delete(credentialId: String) {
        transaction { Passkeys.deleteWhere { Passkeys.credentialId eq credentialId } }
    }

    override fun deleteByProfile(profileId: ProfileId) {
        transaction { Passkeys.deleteWhere { Passkeys.profileId eq profileId.value } }
    }
}

private fun ResultRow.toPasskey(): Passkey =
    Passkey(
        credentialId = this[Passkeys.credentialId],
        profileId = ProfileId(this[Passkeys.profileId]),
        credential = this[Passkeys.credential],
        signCount = this[Passkeys.signCount],
        createdAt = this[Passkeys.createdAt],
    )

private fun ResultRow.toSession(): ProfileSession =
    ProfileSession(
        id = this[Sessions.id],
        profileId = ProfileId(this[Sessions.profileId]),
        tokenHash = this[Sessions.tokenHash],
        tokenIssued = this[Sessions.tokenIssuedAt],
        tokenExpires = this[Sessions.tokenExpiresAt],
        previousTokenHash = this[Sessions.previousTokenHash],
        previousTokenExpires = this[Sessions.previousTokenExpiresAt],
        signedInUntil = this[Sessions.signedInUntil],
    )
