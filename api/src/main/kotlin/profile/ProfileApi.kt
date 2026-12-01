package dev.nilsschlegel.sso.api.profile

import dev.nilsschlegel.sso.app.profile.GetAllProfiles
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

fun Route.profileRoutes(getAllProfiles: GetAllProfiles) {
    route("/api/profiles") {
        get {
            call.respond(getAllProfiles().map { it.toPreview() })
        }
    }
}

@Serializable
data class ProfilePreview(
    val id: Uuid,
    val name: String,
    val avatarUrl: String?
)
