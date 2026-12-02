package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.app.profile.CreateProfile
import dev.nilsschlegel.sso.app.profile.GetAllProfiles
import dev.nilsschlegel.sso.app.profile.GetProfileById
import dev.nilsschlegel.sso.domain.profile.ProfileRepo
import dev.nilsschlegel.sso.infrastructure.profile.ProfileRepoImpl

class Wiring(
    profileRepo: ProfileRepo,
) {
    val getAllProfiles: GetAllProfiles = GetAllProfiles(profileRepo)
    val getProfileById: GetProfileById = GetProfileById(profileRepo)
    val createProfile: CreateProfile = CreateProfile(profileRepo)

    companion object {
        fun exposed(): Wiring = Wiring(
            profileRepo = ProfileRepoImpl()
        )
    }
}
