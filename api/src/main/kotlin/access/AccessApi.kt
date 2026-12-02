package dev.nilsschlegel.sso.api.access

import dev.nilsschlegel.sso.api.ProfileSessions
import dev.nilsschlegel.sso.api.RelyingParties
import dev.nilsschlegel.sso.app.access.AppWithSecret
import dev.nilsschlegel.sso.app.access.CreateApp
import dev.nilsschlegel.sso.app.access.CreateGroup
import dev.nilsschlegel.sso.app.access.DeleteApp
import dev.nilsschlegel.sso.app.access.DeleteGroup
import dev.nilsschlegel.sso.app.access.ListApps
import dev.nilsschlegel.sso.app.access.ListGrants
import dev.nilsschlegel.sso.app.access.ListGroups
import dev.nilsschlegel.sso.app.access.RotateAppSecret
import dev.nilsschlegel.sso.app.access.SetGrant
import dev.nilsschlegel.sso.app.access.UpdateApp
import dev.nilsschlegel.sso.app.access.UpdateGroup
import dev.nilsschlegel.sso.domain.access.App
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

@Serializable
data class AppDto(
    val id: Uuid,
    val name: String,
    val clientId: String,
    val redirectUris: List<String>,
    val permissions: List<String>,
    val createdAt: Instant,
)

fun App.toDto() = AppDto(id.value, name, clientId, redirectUris, permissions, createdAt)

@Serializable
data class AppRequest(
    @JsonSchema.MinLength(1) @JsonSchema.MaxLength(App.MAX_NAME_LENGTH) val name: String,
    val redirectUris: List<String>,
    val permissions: List<String> = emptyList(),
)

@Serializable
data class AppSecretAnswer(
    val app: AppDto,
    @Sensitive val clientSecret: String,
)

fun AppWithSecret.toAnswer() = AppSecretAnswer(app.toDto(), secret)

@Serializable
data class GrantDto(
    val appId: Uuid,
    val permissions: List<String>,
)

fun Grant.toDto() = GrantDto(appId.value, permissions.sorted())

@Serializable
data class GrantRequest(
    val access: Boolean,
    val permissions: List<String> = emptyList(),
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
    val listGrants: ListGrants,
    val setGrant: SetGrant,
)

fun Route.accessRoutes(
    sessions: ProfileSessions,
    relyingParties: RelyingParties,
    feature: AccessFeature,
) {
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
                feature.createApp(sessions.admin(call), body.name, body.redirectUris, body.permissions).toAnswer(),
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
                            body.permissions,
                        ).toDto(),
                )
            }
            post("/secret") { call.respond(feature.rotateAppSecret(sessions.admin(call), call.pathParameter<Uuid>("id")).toAnswer()) }
            delete {
                feature.deleteApp(sessions.admin(call), call.pathParameter<Uuid>("id"))
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
