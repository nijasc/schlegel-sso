package dev.nilsschlegel.sso.api.profile

import dev.nilsschlegel.sso.domain.profile.Profile

fun Profile.toPreview() = ProfilePreview(id.value, name, avatarUrl)
