package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.app.hashPassword
import dev.nilsschlegel.sso.domain.profile.Profile
import dev.nilsschlegel.sso.domain.profile.ProfileId
import dev.nilsschlegel.sso.domain.profile.ProfileRepo
import dev.nilsschlegel.sso.domain.profile.ProfileRequest
import java.util.logging.Logger
import kotlin.time.Clock
import kotlin.uuid.Uuid

class CreateProfile(
    private val repo: ProfileRepo
) {
    private val log = Logger.getLogger(CreateProfile::class.simpleName)

    operator fun invoke(new: ProfileRequest): Profile {
        val admin = repo.count() == 0L

        log.info("Creating new profile (admin: $admin)")

        val newProfile = Profile(
            id = ProfileId(Uuid.random()),
            name = new.name,
            avatarUrl = new.avatarUrl,
            email = new.email,
            passwordHash = hashPassword(new.password),
            createdAt = Clock.System.now(),
            updatedAt = Clock.System.now(),
            permissions = emptyList(),
            administrator = admin
        )
        repo.save(newProfile)
        log.info { "Successfully created new profile (admin: $admin): ${newProfile.id.value}" }
        return newProfile
    }
}
