package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.domain.profile.Profile
import dev.nilsschlegel.sso.domain.profile.ProfileRepo

class GetAllProfiles(private val repo: ProfileRepo) {
    operator fun invoke(): List<Profile> {
        return repo.findAll()
    }
}
