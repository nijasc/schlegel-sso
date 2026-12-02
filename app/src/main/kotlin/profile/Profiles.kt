package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.app.hashPassword
import dev.nilsschlegel.sso.app.randomSecret
import dev.nilsschlegel.sso.app.verifyPassword
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.ProfileRepo
import dev.nilsschlegel.sso.domain.profile.Avatar
import dev.nilsschlegel.sso.domain.profile.AvatarStore
import dev.nilsschlegel.sso.domain.profile.PasskeyRepo
import kotlin.time.Clock
import kotlin.uuid.Uuid

internal fun ProfileRepo.ensureNameFree(
    name: String,
    except: ProfileId? = null,
) {
    val taken = findByName(name)
    if (taken != null && taken.id != except) throw DomainException.Conflict("The name $name is already taken.")
}

internal fun ProfileRepo.ensureEmailFree(
    email: String,
    except: ProfileId? = null,
) {
    val taken = findByEmail(email)
    if (taken != null && taken.id != except) throw DomainException.Conflict("The e-mail $email is already in use.")
}

class ListProfiles(
    private val profileRepo: ProfileRepo,
) {
    operator fun invoke(): List<Profile> = profileRepo.findAll().sortedBy { it.name.lowercase() }
}

class GetProfile(
    private val profileRepo: ProfileRepo,
) {
    operator fun invoke(id: Uuid): Profile = profileRepo.require(id)
}

class CreateOwner(
    private val profileRepo: ProfileRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        name: String,
        email: String,
        password: String,
    ): Profile {
        if (profileRepo.count() > 0) throw DomainException.Forbidden("The owner is already set up.")
        val now = clock.now()
        return profileRepo.insert(
            Profile(
                id = ProfileId(Uuid.random()),
                name = Profile.validName(name),
                email = Profile.validEmail(email),
                avatarKey = null,
                passwordHash = hashPassword(password),
                administrator = true,
                setupComplete = false,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }
}

class CompleteSetup(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        profile: Profile,
        name: String,
    ): Profile {
        val validName = Profile.validName(name)
        profileRepo.ensureNameFree(validName, profile.id)
        if (!profile.administrator && !passkeyRepo.hasAny(profile.id)) {
            throw DomainException.Forbidden("Add a passkey to finish the setup.")
        }
        return profileRepo.update(profile.copy(name = validName, setupComplete = true, updatedAt = clock.now()))
    }
}

class RenameProfile(
    private val profileRepo: ProfileRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        profile: Profile,
        name: String,
    ): Profile {
        val validName = Profile.validName(name)
        profileRepo.ensureNameFree(validName, profile.id)
        return profileRepo.update(profile.copy(name = validName, updatedAt = clock.now()))
    }
}

class ChangePassword(
    private val profileRepo: ProfileRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        profile: Profile,
        currentPassword: String,
        newPassword: String,
    ): Profile {
        if (!profile.administrator) throw DomainException.Forbidden("Only administrators sign in with a password.")
        val current = profile.passwordHash
        if (current != null && !verifyPassword(currentPassword, current)) {
            throw DomainException.Forbidden("The current password is wrong.")
        }
        return profileRepo.update(profile.copy(passwordHash = hashPassword(newPassword), updatedAt = clock.now()))
    }
}

class SetAvatar(
    private val profileRepo: ProfileRepo,
    private val avatarStore: AvatarStore,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        profile: Profile,
        bytes: ByteArray,
    ): Profile {
        if (bytes.size > MAX_AVATAR_BYTES) throw DomainException.Invalid("An avatar can be at most 1 MB.")
        val contentType = imageType(bytes) ?: throw DomainException.Invalid("An avatar must be a PNG, JPEG or WebP image.")
        val key = "avatars/${profile.id.value}/${randomSecret(12)}"
        avatarStore.put(key, Avatar(bytes, contentType))
        val updated = profileRepo.update(profile.copy(avatarKey = key, updatedAt = clock.now()))
        profile.avatarKey?.let(avatarStore::delete)
        return updated
    }

    companion object {
        const val MAX_AVATAR_BYTES = 1024 * 1024

        fun imageType(bytes: ByteArray): String? =
            when {
                bytes.startsWith(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> "image/png"
                bytes.startsWith(0xFF, 0xD8, 0xFF) -> "image/jpeg"
                bytes.size >= 12 &&
                    bytes.startsWith(0x52, 0x49, 0x46, 0x46) &&
                    bytes.copyOfRange(8, 12).contentEquals("WEBP".toByteArray()) -> "image/webp"
                else -> null
            }

        private fun ByteArray.startsWith(vararg prefix: Int): Boolean =
            size >= prefix.size && prefix.indices.all { this[it] == prefix[it].toByte() }
    }
}

class RemoveAvatar(
    private val profileRepo: ProfileRepo,
    private val avatarStore: AvatarStore,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(profile: Profile): Profile {
        val key = profile.avatarKey ?: return profile
        val updated = profileRepo.update(profile.copy(avatarKey = null, updatedAt = clock.now()))
        avatarStore.delete(key)
        return updated
    }
}

class GetAvatar(
    private val profileRepo: ProfileRepo,
    private val avatarStore: AvatarStore,
) {
    operator fun invoke(id: Uuid): Avatar {
        val key = profileRepo.require(id).avatarKey ?: throw DomainException.NotFound("This profile has no avatar.")
        return avatarStore.get(key) ?: throw DomainException.NotFound("This profile has no avatar.")
    }
}
