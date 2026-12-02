package dev.nilsschlegel.sso.domain.access

import dev.nilsschlegel.sso.domain.DomainException
import java.net.URI
import kotlin.time.Instant
import kotlin.uuid.Uuid

@JvmInline
value class AppId(
    val value: Uuid,
)

data class App(
    val id: AppId,
    val name: String,
    val clientId: String,
    val secretHash: String,
    val redirectUris: List<String>,
    val permissions: List<String>,
    val createdAt: Instant,
) {
    override fun toString(): String = "App($clientId)"

    companion object {
        const val MAX_NAME_LENGTH = 64
        const val MAX_PERMISSION_LENGTH = 64
        private val PERMISSION = Regex("^[a-z0-9][a-z0-9_.:-]*$")

        fun validName(name: String): String {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed.length > MAX_NAME_LENGTH) {
                throw DomainException.Invalid("An app name needs 1 to $MAX_NAME_LENGTH characters.")
            }
            return trimmed
        }

        fun validRedirectUris(uris: List<String>): List<String> {
            val cleaned = uris.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (cleaned.isEmpty()) throw DomainException.Invalid("An app needs at least one redirect URL.")
            cleaned.forEach { uri ->
                val parsed = runCatching { URI(uri) }.getOrNull()
                val local = parsed?.host == "localhost" || parsed?.host == "127.0.0.1"
                if (parsed == null ||
                    parsed.fragment != null ||
                    parsed.host.isNullOrEmpty() ||
                    !(parsed.scheme == "https" || (parsed.scheme == "http" && local))
                ) {
                    throw DomainException.Invalid("$uri is not a valid redirect URL. Use https, or http for localhost.")
                }
            }
            return cleaned
        }

        fun validPermissions(permissions: List<String>): List<String> {
            val cleaned = permissions.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
            cleaned.forEach {
                if (it.length > MAX_PERMISSION_LENGTH || !PERMISSION.matches(it)) {
                    throw DomainException.Invalid("$it is not a valid permission. Use lower case letters, digits and . _ : -")
                }
            }
            return cleaned
        }
    }
}

interface AppRepo {
    fun findAll(): List<App>

    fun findById(id: AppId): App?

    fun findByClientId(clientId: String): App?

    fun save(app: App): App

    fun delete(id: AppId)
}

data class Grant(
    val groupId: GroupId,
    val appId: AppId,
    val permissions: Set<String>,
)

interface GrantRepo {
    fun findByGroup(groupId: GroupId): List<Grant>

    fun findByApp(appId: AppId): List<Grant>

    fun set(grant: Grant)

    fun remove(
        groupId: GroupId,
        appId: AppId,
    )
}
