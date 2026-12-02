package dev.nilsschlegel.sso.app.access

import dev.nilsschlegel.sso.app.hashToken
import dev.nilsschlegel.sso.app.randomCode
import dev.nilsschlegel.sso.app.randomSecret
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.Image
import dev.nilsschlegel.sso.domain.ImageStore
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.access.App
import dev.nilsschlegel.sso.domain.access.AppId
import dev.nilsschlegel.sso.domain.access.AppPermission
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
        launchUrl: String?,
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
                    launchUrl = App.validLaunchUrl(launchUrl),
                    imageKey = null,
                    createdAt = clock.now(),
                ),
            )
        return AppWithSecret(app, secret)
    }
}

class UpdateApp(
    private val appRepo: AppRepo,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
        name: String,
        redirectUris: List<String>,
        launchUrl: String?,
    ): App {
        requireAdmin(actor)
        val app = appRepo.require(id)
        return appRepo.save(
            app.copy(
                name = App.validName(name),
                redirectUris = App.validRedirectUris(redirectUris),
                launchUrl = App.validLaunchUrl(launchUrl),
            ),
        )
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
    private val imageStore: ImageStore,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
    ) {
        requireAdmin(actor)
        val app = appRepo.require(id)
        appRepo.delete(app.id)
        app.imageKey?.let(imageStore::delete)
    }
}

class SetAppImage(
    private val appRepo: AppRepo,
    private val imageStore: ImageStore,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
        bytes: ByteArray,
    ): App {
        requireAdmin(actor)
        val app = appRepo.require(id)
        val image = Image.of(bytes)
        val key = "apps/${app.id.value}/${randomSecret(12)}"
        imageStore.put(key, image)
        val updated = appRepo.save(app.copy(imageKey = key))
        app.imageKey?.let(imageStore::delete)
        return updated
    }
}

class RemoveAppImage(
    private val appRepo: AppRepo,
    private val imageStore: ImageStore,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
    ): App {
        requireAdmin(actor)
        val app = appRepo.require(id)
        val key = app.imageKey ?: return app
        val updated = appRepo.save(app.copy(imageKey = null))
        imageStore.delete(key)
        return updated
    }
}

class GetAppImage(
    private val appRepo: AppRepo,
    private val imageStore: ImageStore,
) {
    operator fun invoke(id: Uuid): Image {
        val key = appRepo.require(id).imageKey ?: throw DomainException.NotFound("This app has no image.")
        return imageStore.get(key) ?: throw DomainException.NotFound("This app has no image.")
    }
}

class ListLaunchableApps(
    private val appRepo: AppRepo,
    private val claims: ClaimsBuilder,
) {
    operator fun invoke(profile: Profile): List<App> =
        appRepo
            .findAll()
            .filter { it.launchUrl != null && claims.accessOf(profile, it) != null }
            .sortedBy { it.name.lowercase() }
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
        permissions: Set<AppPermission>,
    ) {
        requireAdmin(actor)
        val group = groupRepo.require(groupId)
        val app = appRepo.require(appId)
        if (access) grantRepo.set(Grant(group.id, app.id, permissions)) else grantRepo.remove(group.id, app.id)
    }
}
