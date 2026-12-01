package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.app.profile.GetAllProfiles
import dev.nilsschlegel.sso.app.profile.GetProfileById
import dev.nilsschlegel.sso.domain.profile.ProfileRepo
import dev.nilsschlegel.sso.infrastructure.profile.ProfileRepoImpl

class Wiring(
    profileRepo: ProfileRepo,
) {
    val getAllProfiles: GetAllProfiles = GetAllProfiles(profileRepo)
    val getProfileById: GetProfileById = GetProfileById(profileRepo)

    companion object {
        fun inMemory(): Wiring = Wiring(
            profileRepo = ProfileRepoImpl()
        )
    }
}
