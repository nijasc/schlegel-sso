package dev.nilsschlegel.sso.domain.access

import dev.nilsschlegel.sso.domain.DomainException
import java.net.URI
import kotlin.time.Instant
import kotlin.uuid.Uuid

@JvmInline
value class AppId(
    val value: Uuid,
)

enum class AppPermission {
    USER,
    ADMIN,
    ;

    val claim: String get() = name.lowercase()
}

data class App(
    val id: AppId,
    val name: String,
    val clientId: String,
    val secretHash: String,
    val redirectUris: List<String>,
    val launchUrl: String?,
    val imageKey: String?,
    val createdAt: Instant,
) {
    override fun toString(): String = "App($clientId)"

    companion object {
        const val MAX_NAME_LENGTH = 64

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
            cleaned.forEach {
                if (!isWebAddress(
                        it,
                        allowFragment = false,
                    )
                ) {
                    throw DomainException.Invalid("$it is not a valid redirect URL. Use https, or http for localhost.")
                }
            }
            return cleaned
        }

        fun validLaunchUrl(url: String?): String? {
            val trimmed = url?.trim()?.ifEmpty { null } ?: return null
            if (!isWebAddress(trimmed, allowFragment = true)) {
                throw DomainException.Invalid("$trimmed is not a valid launch URL. Use https, or http for localhost.")
            }
            return trimmed
        }

        private fun isWebAddress(
            uri: String,
            allowFragment: Boolean,
        ): Boolean {
            val parsed = runCatching { URI(uri) }.getOrNull() ?: return false
            val local = parsed.host == "localhost" || parsed.host == "127.0.0.1"
            return !parsed.host.isNullOrEmpty() &&
                (allowFragment || parsed.fragment == null) &&
                (parsed.scheme == "https" || (parsed.scheme == "http" && local))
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
    val permissions: Set<AppPermission>,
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
