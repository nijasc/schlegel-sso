package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.profile.Profile
import dev.nilsschlegel.sso.domain.profile.ProfileId
import dev.nilsschlegel.sso.domain.profile.ProfileRepo
import kotlin.uuid.Uuid

class GetProfileById(private val repo: ProfileRepo) {
    operator fun invoke(id: Uuid): Profile {
        return repo.findById(ProfileId(id)) ?: throw DomainException.NotFound("Could not find profile with id: $id")
    }
}
