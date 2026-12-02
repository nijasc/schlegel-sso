package dev.nilsschlegel.sso.api.access

import dev.nilsschlegel.sso.api.ImageUpload
import dev.nilsschlegel.sso.api.ProfileSessions
import dev.nilsschlegel.sso.api.RelyingParties
import dev.nilsschlegel.sso.api.bytes
import dev.nilsschlegel.sso.api.respondImage
import dev.nilsschlegel.sso.api.versionedImageUrl
import dev.nilsschlegel.sso.app.access.AppWithSecret
import dev.nilsschlegel.sso.app.access.CreateApp
import dev.nilsschlegel.sso.app.access.CreateGroup
import dev.nilsschlegel.sso.app.access.DeleteApp
import dev.nilsschlegel.sso.app.access.DeleteGroup
import dev.nilsschlegel.sso.app.access.GetAppImage
import dev.nilsschlegel.sso.app.access.ListApps
import dev.nilsschlegel.sso.app.access.ListGrants
import dev.nilsschlegel.sso.app.access.ListGroups
import dev.nilsschlegel.sso.app.access.ListLaunchableApps
import dev.nilsschlegel.sso.app.access.RemoveAppImage
import dev.nilsschlegel.sso.app.access.RotateAppSecret
import dev.nilsschlegel.sso.app.access.SetAppImage
import dev.nilsschlegel.sso.app.access.SetGrant
import dev.nilsschlegel.sso.app.access.UpdateApp
import dev.nilsschlegel.sso.app.access.UpdateGroup
import dev.nilsschlegel.sso.domain.access.App
import dev.nilsschlegel.sso.domain.access.AppPermission
import dev.nilsschlegel.sso.domain.access.Grant
import dev.nilsschlegel.sso.domain.access.Group
import io.github.nijasc.ktor.svelte.Sensitive
import io.github.nijasc.ktor.svelte.pathParameter
import io.ktor.http.HttpStatusCode
import io.ktor.openapi.JsonSchema
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable
import kotlin.time.Instant
import kotlin.uuid.Uuid

@Serializable
data class GroupDto(
    val id: Uuid,
    val name: String,
    val members: List<Uuid>,
)

fun Group.toDto() = GroupDto(id.value, name, members.map { it.value }.sorted())

@Serializable
data class GroupRequest(
    @JsonSchema.MinLength(1) @JsonSchema.MaxLength(Group.MAX_NAME_LENGTH) val name: String,
    val members: List<Uuid> = emptyList(),
)

fun App.imageUrl(): String? = versionedImageUrl("/api/apps/${id.value}/image", imageKey)

@Serializable
data class AppDto(
    val id: Uuid,
    val name: String,
    val clientId: String,
    val redirectUris: List<String>,
    val launchUrl: String?,
    val imageUrl: String?,
    val createdAt: Instant,
)

fun App.toDto() = AppDto(id.value, name, clientId, redirectUris, launchUrl, imageUrl(), createdAt)

@Serializable
data class AppRequest(
    @JsonSchema.MinLength(1) @JsonSchema.MaxLength(App.MAX_NAME_LENGTH) val name: String,
    val redirectUris: List<String>,
    val launchUrl: String? = null,
)

@Serializable
data class AppSecretAnswer(
    val app: AppDto,
    @Sensitive val clientSecret: String,
)

fun AppWithSecret.toAnswer() = AppSecretAnswer(app.toDto(), secret)

@Serializable
data class LauncherApp(
    val id: Uuid,
    val name: String,
    val imageUrl: String?,
    val launchUrl: String,
)

@Serializable
data class GrantDto(
    val appId: Uuid,
    val permissions: List<AppPermission>,
)

fun Grant.toDto() = GrantDto(appId.value, permissions.sorted())

@Serializable
data class GrantRequest(
    val access: Boolean,
    val permissions: List<AppPermission> = emptyList(),
)

@Serializable
data class OidcInfo(
    val issuer: String,
    val discoveryUrl: String,
)

class AccessFeature(
    val listGroups: ListGroups,
    val createGroup: CreateGroup,
    val updateGroup: UpdateGroup,
    val deleteGroup: DeleteGroup,
    val listApps: ListApps,
    val createApp: CreateApp,
    val updateApp: UpdateApp,
    val rotateAppSecret: RotateAppSecret,
    val deleteApp: DeleteApp,
    val setAppImage: SetAppImage,
    val removeAppImage: RemoveAppImage,
    val getAppImage: GetAppImage,
    val listLaunchableApps: ListLaunchableApps,
    val listGrants: ListGrants,
    val setGrant: SetGrant,
)

fun Route.accessRoutes(
    sessions: ProfileSessions,
    relyingParties: RelyingParties,
    feature: AccessFeature,
) {
    get("/api/apps/{id}/image") { call.respondImage(feature.getAppImage(call.pathParameter<Uuid>("id"))) }
    get("/api/me/apps") {
        val apps = feature.listLaunchableApps(sessions.profile(call))
        call.respond(apps.map { LauncherApp(it.id.value, it.name, it.imageUrl(), it.launchUrl.orEmpty()) })
    }
    route("/api/admin/groups") {
        get { call.respond(feature.listGroups(sessions.admin(call)).map { it.toDto() }) }
        post {
            val body = call.receive<GroupRequest>()
            val actor = sessions.admin(call)
            val created = feature.createGroup(actor, body.name)
            val group =
                if (body.members.isEmpty()) {
                    created
                } else {
                    feature.updateGroup(
                        actor,
                        created.id.value,
                        body.name,
                        body.members.toSet(),
                    )
                }
            call.respond(HttpStatusCode.Created, group.toDto())
        }
        route("/{id}") {
            put {
                val body = call.receive<GroupRequest>()
                call.respond(
                    feature.updateGroup(sessions.admin(call), call.pathParameter<Uuid>("id"), body.name, body.members.toSet()).toDto(),
                )
            }
            delete {
                feature.deleteGroup(sessions.admin(call), call.pathParameter<Uuid>("id"))
                call.respond(HttpStatusCode.NoContent)
            }
            get("/grants") { call.respond(feature.listGrants(sessions.admin(call), call.pathParameter<Uuid>("id")).map { it.toDto() }) }
            put("/grants/{appId}") {
                val body = call.receive<GrantRequest>()
                feature.setGrant(
                    sessions.admin(call),
                    call.pathParameter<Uuid>("id"),
                    call.pathParameter<Uuid>("appId"),
                    body.access,
                    body.permissions.toSet(),
                )
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
    route("/api/admin/apps") {
        get { call.respond(feature.listApps(sessions.admin(call)).map { it.toDto() }) }
        get("/oidc") {
            sessions.admin(call)
            val issuer = relyingParties.of(call).origin
            call.respond(OidcInfo(issuer, "$issuer$DISCOVERY_PATH"))
        }
        post {
            val body = call.receive<AppRequest>()
            call.respond(
                HttpStatusCode.Created,
                feature.createApp(sessions.admin(call), body.name, body.redirectUris, body.launchUrl).toAnswer(),
            )
        }
        route("/{id}") {
            put {
                val body = call.receive<AppRequest>()
                call.respond(
                    feature
                        .updateApp(
                            sessions.admin(call),
                            call.pathParameter<Uuid>("id"),
                            body.name,
                            body.redirectUris,
                            body.launchUrl,
                        ).toDto(),
                )
            }
            post("/secret") { call.respond(feature.rotateAppSecret(sessions.admin(call), call.pathParameter<Uuid>("id")).toAnswer()) }
            put("/image") {
                val body = call.receive<ImageUpload>()
                call.respond(feature.setAppImage(sessions.admin(call), call.pathParameter<Uuid>("id"), body.bytes()).toDto())
            }
            delete("/image") { call.respond(feature.removeAppImage(sessions.admin(call), call.pathParameter<Uuid>("id")).toDto()) }
            delete {
                feature.deleteApp(sessions.admin(call), call.pathParameter<Uuid>("id"))
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
