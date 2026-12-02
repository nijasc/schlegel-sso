package dev.nilsschlegel.sso.api.profile

import dev.nilsschlegel.sso.domain.profile.Profile

fun Profile.toPreview() = ProfilePreview(id.value, name, avatarUrl, administrator)

fun ProfileRequest.toRequest() = dev.nilsschlegel.sso.domain.profile.ProfileRequest(
    name = this.name,
    email = this.email,
    avatarUrl = this.avatarUrl,
    password = password
)
