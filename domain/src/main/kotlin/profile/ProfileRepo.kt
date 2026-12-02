package dev.nilsschlegel.sso.domain.profile

interface ProfileRepo {
    fun findAll(): List<Profile>
    fun findById(id: ProfileId): Profile?
    fun save(profile: Profile): Profile
    fun delete(id: ProfileId)
    fun count(): Long
}
