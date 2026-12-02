package dev.nilsschlegel.sso.api.profile

import dev.nilsschlegel.sso.app.profile.CreateProfile
import dev.nilsschlegel.sso.app.profile.GetAllProfiles
import dev.nilsschlegel.sso.app.profile.GetProfileById
import dev.nilsschlegel.sso.domain.profile.Profile
import io.github.nijasc.ktor.svelte.Rule
import io.github.nijasc.ktor.svelte.pathParameter
import io.ktor.http.HttpStatusCode
import io.ktor.openapi.JsonSchema
import io.ktor.server.request.receive
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

fun Route.profileRoutes(getAllProfiles: GetAllProfiles, getProfileById: GetProfileById, createProfile: CreateProfile) {
    route("/api/profiles") {
        get {
            call.respond(getAllProfiles().map { it.toPreview() })
        }
        post {
            val preview = call.receive<ProfileRequest>()
            val new = createProfile(preview.toRequest())
            call.respond(HttpStatusCode.Created, new.toPreview())
        }
        route("/{id}") {
            get {
                val id = call.pathParameter<Uuid>("id")
                call.respond(getProfileById(id).toPreview())
            }
        }
    }
}

@Serializable
data class ProfilePreview(
    val id: Uuid, val name: String, val avatarUrl: String?, val admin: Boolean
)

@Serializable
data class ProfileRequest(
    @JsonSchema.MinLength(Profile.MIN_NAME_LENGTH) @JsonSchema.MaxLength(Profile.MAX_NAME_LENGTH) val name: String,
    @Rule.Email val email: String,
    @Rule.WebAddress val avatarUrl: String?,
    @Rule.StrongPassword val password: String
)
