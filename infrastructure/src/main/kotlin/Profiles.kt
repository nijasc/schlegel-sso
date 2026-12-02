package dev.nilsschlegel.sso.infrastructure

import dev.nilsschlegel.sso.domain.Profile
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.datetime.timestamp

object Profiles : Table("profiles") {
    val id = uuid("id")
    val name = varchar("name", Profile.MAX_NAME_LENGTH).uniqueIndex()
    val email = varchar("email", Profile.MAX_EMAIL_LENGTH).uniqueIndex()
    val avatarKey = text("avatar_key").nullable()
    val passwordHash = text("password_hash").nullable()
    val administrator = bool("administrator").default(false)
    val setupComplete = bool("setup_complete").default(false)
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")

    override val primaryKey: PrimaryKey = PrimaryKey(id)
}
