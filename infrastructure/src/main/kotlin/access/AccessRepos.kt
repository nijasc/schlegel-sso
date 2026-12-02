package dev.nilsschlegel.sso.infrastructure.access

import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.access.AccessToken
import dev.nilsschlegel.sso.domain.access.AccessTokenRepo
import dev.nilsschlegel.sso.domain.access.App
import dev.nilsschlegel.sso.domain.access.AppId
import dev.nilsschlegel.sso.domain.access.AppPermission
import dev.nilsschlegel.sso.domain.access.AppRepo
import dev.nilsschlegel.sso.domain.access.Grant
import dev.nilsschlegel.sso.domain.access.GrantRepo
import dev.nilsschlegel.sso.domain.access.Group
import dev.nilsschlegel.sso.domain.access.GroupId
import dev.nilsschlegel.sso.domain.access.GroupRepo
import dev.nilsschlegel.sso.infrastructure.Profiles
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.TextColumnType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.lowerCase
import org.jetbrains.exposed.v1.datetime.timestamp
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.upsert
import kotlin.time.Instant

object Groups : Table("groups") {
    val id = uuid("id")
    val name = varchar("name", Group.MAX_NAME_LENGTH).uniqueIndex()

    override val primaryKey: PrimaryKey = PrimaryKey(id)
}

object GroupMembers : Table("group_members") {
    val groupId = reference("group_id", Groups.id, onDelete = ReferenceOption.CASCADE)
    val profileId = reference("profile_id", Profiles.id, onDelete = ReferenceOption.CASCADE).index()

    override val primaryKey: PrimaryKey = PrimaryKey(groupId, profileId)
}

object Apps : Table("apps") {
    val id = uuid("id")
    val name = varchar("name", App.MAX_NAME_LENGTH)
    val clientId = varchar("client_id", 64).uniqueIndex()
    val secretHash = varchar("secret_hash", 64)
    val redirectUris = array("redirect_uris", TextColumnType())
    val launchUrl = text("launch_url").nullable()
    val imageKey = text("image_key").nullable()
    val createdAt = timestamp("created_at")

    override val primaryKey: PrimaryKey = PrimaryKey(id)
}

object Grants : Table("grants") {
    val groupId = reference("group_id", Groups.id, onDelete = ReferenceOption.CASCADE)
    val appId = reference("app_id", Apps.id, onDelete = ReferenceOption.CASCADE).index()
    val permissions = array("permissions", TextColumnType())

    override val primaryKey: PrimaryKey = PrimaryKey(groupId, appId)
}

object AccessTokens : Table("access_tokens") {
    val tokenHash = varchar("token_hash", 64)
    val profileId = reference("profile_id", Profiles.id, onDelete = ReferenceOption.CASCADE)
    val appId = reference("app_id", Apps.id, onDelete = ReferenceOption.CASCADE)
    val scopes = array("scopes", TextColumnType())
    val expiresAt = timestamp("expires_at").index()

    override val primaryKey: PrimaryKey = PrimaryKey(tokenHash)
}

class GroupRepoImpl : GroupRepo {
    override fun findAll(): List<Group> = transaction { load(Groups.selectAll().toList()) }

    override fun findById(id: GroupId): Group? =
        transaction {
            load(Groups.selectAll().where { Groups.id eq id.value }.toList()).singleOrNull()
        }

    override fun findByName(name: String): Group? =
        transaction { load(Groups.selectAll().where { Groups.name.lowerCase() eq name.lowercase() }.toList()).firstOrNull() }

    override fun groupsOf(profileId: ProfileId): List<Group> =
        transaction {
            val ids = GroupMembers.selectAll().where { GroupMembers.profileId eq profileId.value }.map { it[GroupMembers.groupId] }
            if (ids.isEmpty()) emptyList() else load(Groups.selectAll().where { Groups.id inList ids }.toList())
        }

    override fun save(group: Group): Group =
        transaction {
            Groups.upsert {
                it[id] = group.id.value
                it[name] = group.name
            }
            GroupMembers.deleteWhere { GroupMembers.groupId eq group.id.value }
            GroupMembers.batchInsert(group.members) { member ->
                this[GroupMembers.groupId] = group.id.value
                this[GroupMembers.profileId] = member.value
            }
            group
        }

    override fun delete(id: GroupId) {
        transaction { Groups.deleteWhere { Groups.id eq id.value } }
    }

    private fun load(rows: List<ResultRow>): List<Group> {
        if (rows.isEmpty()) return emptyList()
        val ids = rows.map { it[Groups.id] }
        val members =
            GroupMembers
                .selectAll()
                .where { GroupMembers.groupId inList ids }
                .groupBy({ it[GroupMembers.groupId] }, { ProfileId(it[GroupMembers.profileId]) })
        return rows.map { row -> Group(GroupId(row[Groups.id]), row[Groups.name], members[row[Groups.id]].orEmpty().toSet()) }
    }
}

class AppRepoImpl : AppRepo {
    override fun findAll(): List<App> = transaction { Apps.selectAll().map { it.toApp() } }

    override fun findById(id: AppId): App? =
        transaction {
            Apps
                .selectAll()
                .where { Apps.id eq id.value }
                .singleOrNull()
                ?.toApp()
        }

    override fun findByClientId(clientId: String): App? =
        transaction {
            Apps
                .selectAll()
                .where { Apps.clientId eq clientId }
                .singleOrNull()
                ?.toApp()
        }

    override fun save(app: App): App =
        transaction {
            Apps.upsert {
                it[id] = app.id.value
                it[name] = app.name
                it[clientId] = app.clientId
                it[secretHash] = app.secretHash
                it[redirectUris] = app.redirectUris
                it[launchUrl] = app.launchUrl
                it[imageKey] = app.imageKey
                it[createdAt] = app.createdAt
            }
            app
        }

    override fun delete(id: AppId) {
        transaction { Apps.deleteWhere { Apps.id eq id.value } }
    }

    private fun ResultRow.toApp(): App =
        App(
            id = AppId(this[Apps.id]),
            name = this[Apps.name],
            clientId = this[Apps.clientId],
            secretHash = this[Apps.secretHash],
            redirectUris = this[Apps.redirectUris],
            launchUrl = this[Apps.launchUrl],
            imageKey = this[Apps.imageKey],
            createdAt = this[Apps.createdAt],
        )
}

class GrantRepoImpl : GrantRepo {
    override fun findByGroup(groupId: GroupId): List<Grant> =
        transaction { Grants.selectAll().where { Grants.groupId eq groupId.value }.map { it.toGrant() } }

    override fun findByApp(appId: AppId): List<Grant> =
        transaction {
            Grants.selectAll().where { Grants.appId eq appId.value }.map { it.toGrant() }
        }

    override fun set(grant: Grant) {
        transaction {
            Grants.upsert {
                it[groupId] = grant.groupId.value
                it[appId] = grant.appId.value
                it[permissions] = grant.permissions.map { permission -> permission.name }.sorted()
            }
        }
    }

    override fun remove(
        groupId: GroupId,
        appId: AppId,
    ) {
        transaction { Grants.deleteWhere { (Grants.groupId eq groupId.value) and (Grants.appId eq appId.value) } }
    }

    private fun ResultRow.toGrant(): Grant =
        Grant(
            GroupId(this[Grants.groupId]),
            AppId(this[Grants.appId]),
            this[Grants.permissions].mapNotNull { name -> AppPermission.entries.firstOrNull { it.name == name } }.toSet(),
        )
}

class AccessTokenRepoImpl : AccessTokenRepo {
    override fun save(token: AccessToken) {
        transaction {
            AccessTokens.insert {
                it[tokenHash] = token.tokenHash
                it[profileId] = token.profileId.value
                it[appId] = token.appId.value
                it[scopes] = token.scopes.sorted()
                it[expiresAt] = token.expires
            }
        }
    }

    override fun find(tokenHash: String): AccessToken? =
        transaction {
            AccessTokens.selectAll().where { AccessTokens.tokenHash eq tokenHash }.singleOrNull()?.let {
                AccessToken(
                    it[AccessTokens.tokenHash],
                    ProfileId(it[AccessTokens.profileId]),
                    AppId(it[AccessTokens.appId]),
                    it[AccessTokens.scopes].toSet(),
                    it[AccessTokens.expiresAt],
                )
            }
        }

    override fun deleteExpired(now: Instant) {
        transaction { AccessTokens.deleteWhere { AccessTokens.expiresAt lessEq now } }
    }
}
