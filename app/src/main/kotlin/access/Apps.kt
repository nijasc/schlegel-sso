package dev.nilsschlegel.sso.app.access

import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.randomCode
import dev.nilsschlegel.sso.app.randomSecret
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.access.App
import dev.nilsschlegel.sso.domain.access.AppId
import dev.nilsschlegel.sso.domain.access.AppRepo
import dev.nilsschlegel.sso.domain.access.Grant
import dev.nilsschlegel.sso.domain.access.GrantRepo
import dev.nilsschlegel.sso.domain.access.GroupRepo
import kotlin.time.Clock
import kotlin.uuid.Uuid

class AppWithSecret(
    val app: App,
    val secret: String,
)

internal fun AppRepo.require(id: Uuid): App = findById(AppId(id)) ?: throw DomainException.NotFound("Could not find app with id: $id")

internal fun clientIdFor(name: String): String {
    val slug =
        name
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .take(32)
            .trim('-')
            .ifEmpty { "app" }
    return "$slug-${randomCode(5)}"
}

class ListApps(
    private val appRepo: AppRepo,
) {
    operator fun invoke(actor: Profile): List<App> {
        requireAdmin(actor)
        return appRepo.findAll().sortedBy { it.name.lowercase() }
    }
}

class CreateApp(
    private val appRepo: AppRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        actor: Profile,
        name: String,
        redirectUris: List<String>,
        permissions: List<String>,
    ): AppWithSecret {
        requireAdmin(actor)
        val validName = App.validName(name)
        var clientId = clientIdFor(validName)
        while (appRepo.findByClientId(clientId) != null) clientId = clientIdFor(validName)
        val secret = randomSecret()
        val app =
            appRepo.save(
                App(
                    id = AppId(Uuid.random()),
                    name = validName,
                    clientId = clientId,
                    secretHash = hashToken(secret),
                    redirectUris = App.validRedirectUris(redirectUris),
                    permissions = App.validPermissions(permissions),
                    createdAt = clock.now(),
                ),
            )
        return AppWithSecret(app, secret)
    }
}

class UpdateApp(
    private val appRepo: AppRepo,
    private val grantRepo: GrantRepo,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
        name: String,
        redirectUris: List<String>,
        permissions: List<String>,
    ): App {
        requireAdmin(actor)
        val app = appRepo.require(id)
        val validPermissions = App.validPermissions(permissions)
        val updated =
            appRepo.save(
                app.copy(
                    name = App.validName(name),
                    redirectUris = App.validRedirectUris(redirectUris),
                    permissions = validPermissions,
                ),
            )
        grantRepo.findByApp(app.id).forEach { grant ->
            val kept = grant.permissions.intersect(validPermissions.toSet())
            if (kept != grant.permissions) grantRepo.set(grant.copy(permissions = kept))
        }
        return updated
    }
}

class RotateAppSecret(
    private val appRepo: AppRepo,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
    ): AppWithSecret {
        requireAdmin(actor)
        val secret = randomSecret()
        return AppWithSecret(appRepo.save(appRepo.require(id).copy(secretHash = hashToken(secret))), secret)
    }
}

class DeleteApp(
    private val appRepo: AppRepo,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
    ) {
        requireAdmin(actor)
        appRepo.delete(appRepo.require(id).id)
    }
}

class ListGrants(
    private val groupRepo: GroupRepo,
    private val grantRepo: GrantRepo,
) {
    operator fun invoke(
        actor: Profile,
        groupId: Uuid,
    ): List<Grant> {
        requireAdmin(actor)
        return grantRepo.findByGroup(groupRepo.require(groupId).id)
    }
}

class SetGrant(
    private val groupRepo: GroupRepo,
    private val appRepo: AppRepo,
    private val grantRepo: GrantRepo,
) {
    operator fun invoke(
        actor: Profile,
        groupId: Uuid,
        appId: Uuid,
        access: Boolean,
        permissions: Set<String>,
    ) {
        requireAdmin(actor)
        val group = groupRepo.require(groupId)
        val app = appRepo.require(appId)
        if (!access) {
            grantRepo.remove(group.id, app.id)
            return
        }
        val unknown = permissions - app.permissions.toSet()
        if (unknown.isNotEmpty()) throw DomainException.Invalid("${app.name} has no permission ${unknown.first()}.")
        grantRepo.set(Grant(group.id, app.id, permissions))
    }
}
