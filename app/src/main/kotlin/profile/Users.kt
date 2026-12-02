package dev.nilsschlegel.sso.app.profile

import dev.nilsschlegel.sso.app.generatePassword
import dev.nilsschlegel.sso.app.hashPassword
import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.ProfileRepo
import dev.nilsschlegel.sso.domain.profile.AvatarStore
import dev.nilsschlegel.sso.domain.profile.PasskeyRepo
import dev.nilsschlegel.sso.domain.profile.SessionRepo
import kotlin.time.Clock
import kotlin.uuid.Uuid

class UserOverview(
    val profile: Profile,
    val passkeys: Int,
)

class IssuedPassword(
    val profile: Profile,
    val password: String,
)

fun requireAdministrator(actor: Profile) {
    if (!actor.administrator) throw DomainException.Forbidden("Only administrators can do this.")
}

class ListUsers(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
) {
    operator fun invoke(actor: Profile): List<UserOverview> {
        requireAdministrator(actor)
        return profileRepo.findAll().sortedBy { it.name.lowercase() }.map { UserOverview(it, passkeyRepo.findByProfile(it.id).size) }
    }
}

class CreateUser(
    private val profileRepo: ProfileRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        actor: Profile,
        name: String,
        email: String,
        administrator: Boolean,
    ): IssuedPassword {
        requireAdministrator(actor)
        val validName = Profile.validName(name)
        val validEmail = Profile.validEmail(email)
        profileRepo.ensureNameFree(validName)
        profileRepo.ensureEmailFree(validEmail)
        val password = generatePassword()
        val now = clock.now()
        val profile =
            profileRepo.insert(
                Profile(
                    id = ProfileId(Uuid.random()),
                    name = validName,
                    email = validEmail,
                    avatarKey = null,
                    passwordHash = hashPassword(password),
                    administrator = administrator,
                    setupComplete = false,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        return IssuedPassword(profile, password)
    }
}

class UpdateUser(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
        name: String,
        email: String,
        administrator: Boolean,
    ): Profile {
        requireAdministrator(actor)
        val profile = profileRepo.require(id)
        val validName = Profile.validName(name)
        val validEmail = Profile.validEmail(email)
        profileRepo.ensureNameFree(validName, profile.id)
        profileRepo.ensureEmailFree(validEmail, profile.id)
        if (profile.administrator && !administrator) {
            if (profile.id == actor.id) throw DomainException.Forbidden("You cannot remove your own administrator rights.")
            if (profileRepo.countAdministrators() <= 1) throw DomainException.Forbidden("There must be at least one administrator.")
        }
        val dropPassword = !administrator && passkeyRepo.hasAny(profile.id)
        return profileRepo.update(
            profile.copy(
                name = validName,
                email = validEmail,
                administrator = administrator,
                passwordHash = if (dropPassword) null else profile.passwordHash,
                updatedAt = clock.now(),
            ),
        )
    }
}

class ResetUser(
    private val profileRepo: ProfileRepo,
    private val passkeyRepo: PasskeyRepo,
    private val sessionRepo: SessionRepo,
    private val clock: Clock = Clock.System,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
    ): IssuedPassword {
        requireAdministrator(actor)
        val profile = profileRepo.require(id)
        if (profile.id == actor.id) throw DomainException.Forbidden("You cannot reset yourself.")
        val password = generatePassword()
        passkeyRepo.deleteByProfile(profile.id)
        sessionRepo.deleteByProfile(profile.id)
        val updated =
            profileRepo.update(profile.copy(passwordHash = hashPassword(password), setupComplete = false, updatedAt = clock.now()))
        return IssuedPassword(updated, password)
    }
}

class DeleteUser(
    private val profileRepo: ProfileRepo,
    private val avatarStore: AvatarStore,
) {
    operator fun invoke(
        actor: Profile,
        id: Uuid,
    ) {
        requireAdministrator(actor)
        val profile = profileRepo.require(id)
        if (profile.id == actor.id) throw DomainException.Forbidden("You cannot delete yourself.")
        profileRepo.delete(profile.id)
        profile.avatarKey?.let(avatarStore::delete)
    }
}
