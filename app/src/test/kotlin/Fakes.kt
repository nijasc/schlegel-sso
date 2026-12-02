package dev.nilsschlegel.sso.app

import dev.nilsschlegel.sso.domain.DomainException
import dev.nilsschlegel.sso.domain.Image
import dev.nilsschlegel.sso.domain.ImageStore
import dev.nilsschlegel.sso.domain.Profile
import dev.nilsschlegel.sso.domain.ProfileId
import dev.nilsschlegel.sso.domain.ProfileRepo
import dev.nilsschlegel.sso.domain.access.AccessToken
import dev.nilsschlegel.sso.domain.access.AccessTokenRepo
import dev.nilsschlegel.sso.domain.access.App
import dev.nilsschlegel.sso.domain.access.AppId
import dev.nilsschlegel.sso.domain.access.AppRepo
import dev.nilsschlegel.sso.domain.access.Grant
import dev.nilsschlegel.sso.domain.access.GrantRepo
import dev.nilsschlegel.sso.domain.access.Group
import dev.nilsschlegel.sso.domain.access.GroupId
import dev.nilsschlegel.sso.domain.access.GroupRepo
import dev.nilsschlegel.sso.domain.access.IdTokenRequest
import dev.nilsschlegel.sso.domain.access.TokenSigner
import dev.nilsschlegel.sso.domain.profile.Passkey
import dev.nilsschlegel.sso.domain.profile.PasskeyAssertion
import dev.nilsschlegel.sso.domain.profile.PasskeyCeremony
import dev.nilsschlegel.sso.domain.profile.PasskeyRepo
import dev.nilsschlegel.sso.domain.profile.PasskeyVerifier
import dev.nilsschlegel.sso.domain.profile.ProfileSession
import dev.nilsschlegel.sso.domain.profile.SessionRepo
import dev.nilsschlegel.sso.domain.profile.VerifiedRegistration
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.uuid.Uuid

class TestClock(
    var now: Instant = Instant.parse("2026-01-01T00:00:00Z"),
) : Clock {
    override fun now(): Instant = now

    fun advance(duration: Duration) {
        now += duration
    }
}

const val KNOWN_PASSWORD = "correct horse battery staple"

val KNOWN_PASSWORD_HASH: String by lazy { hashPassword(KNOWN_PASSWORD) }

fun testProfile(
    name: String = "Alice",
    email: String = "${name.lowercase().replace(" ", ".")}@example.com",
    administrator: Boolean = false,
    passwordHash: String? = KNOWN_PASSWORD_HASH,
    avatarKey: String? = null,
    setupComplete: Boolean = true,
    at: Instant = Instant.parse("2025-06-01T00:00:00Z"),
): Profile =
    Profile(
        id = ProfileId(Uuid.random()),
        name = name,
        email = email,
        avatarKey = avatarKey,
        passwordHash = passwordHash,
        administrator = administrator,
        setupComplete = setupComplete,
        createdAt = at,
        updatedAt = at,
    )

class FakeProfileRepo : ProfileRepo {
    val profiles = linkedMapOf<ProfileId, Profile>()
    var updates = 0

    fun add(profile: Profile): Profile = profile.also { profiles[it.id] = it }

    override fun findAll(): List<Profile> = profiles.values.toList()

    override fun findById(id: ProfileId): Profile? = profiles[id]

    override fun findByName(name: String): Profile? = profiles.values.firstOrNull { it.name.lowercase() == name.lowercase() }

    override fun findByEmail(email: String): Profile? = profiles.values.firstOrNull { it.email == email.lowercase() }

    override fun insert(profile: Profile): Profile {
        check(profile.id !in profiles) { "duplicate id" }
        profiles[profile.id] = profile
        return profile
    }

    override fun update(profile: Profile): Profile {
        check(profile.id in profiles) { "unknown profile" }
        updates++
        profiles[profile.id] = profile
        return profile
    }

    override fun delete(id: ProfileId) {
        profiles.remove(id)
    }

    override fun count(): Long = profiles.size.toLong()

    override fun countAdministrators(): Long = profiles.values.count { it.administrator }.toLong()
}

class FakeSessionRepo : SessionRepo {
    val sessions = linkedMapOf<Uuid, ProfileSession>()

    override fun save(session: ProfileSession): ProfileSession = session.also { sessions[it.id] = it }

    override fun findByToken(
        tokenHash: String,
        now: Instant,
    ): ProfileSession? =
        sessions.values.singleOrNull {
            it.tokenHash == tokenHash ||
                (it.previousTokenHash == tokenHash && it.previousTokenExpires != null && it.previousTokenExpires!! > now)
        }

    override fun update(session: ProfileSession): ProfileSession {
        check(session.id in sessions) { "unknown session" }
        sessions[session.id] = session
        return session
    }

    override fun rotate(
        session: ProfileSession,
        expectedTokenHash: String,
    ): Boolean {
        if (sessions[session.id]?.tokenHash != expectedTokenHash) return false
        sessions[session.id] = session
        return true
    }

    override fun delete(id: Uuid) {
        sessions.remove(id)
    }

    override fun deleteByProfile(profileId: ProfileId) {
        sessions.values.removeIf { it.profileId == profileId }
    }

    override fun deleteExpired(now: Instant) {
        sessions.values.removeIf { it.tokenExpires <= now || it.signedInUntil <= now }
    }
}

class FakePasskeyRepo : PasskeyRepo {
    val passkeys = linkedMapOf<String, Passkey>()

    fun add(
        profileId: ProfileId,
        credentialId: String = Uuid.random().toString(),
        signCount: Long = 0,
        createdAt: Instant = Instant.parse("2025-06-01T00:00:00Z"),
    ): Passkey = save(Passkey(credentialId, profileId, byteArrayOf(1, 2, 3), signCount, createdAt))

    override fun hasAny(profileId: ProfileId): Boolean = passkeys.values.any { it.profileId == profileId }

    override fun findByProfile(profileId: ProfileId): List<Passkey> = passkeys.values.filter { it.profileId == profileId }

    override fun find(credentialId: String): Passkey? = passkeys[credentialId]

    override fun save(passkey: Passkey): Passkey {
        check(passkey.credentialId !in passkeys) { "duplicate credential" }
        passkeys[passkey.credentialId] = passkey
        return passkey
    }

    override fun updateSignCount(
        credentialId: String,
        signCount: Long,
    ) {
        val old = passkeys.getValue(credentialId)
        passkeys[credentialId] = Passkey(old.credentialId, old.profileId, old.credential, signCount, old.createdAt)
    }

    override fun delete(credentialId: String) {
        passkeys.remove(credentialId)
    }

    override fun deleteByProfile(profileId: ProfileId) {
        passkeys.values.removeIf { it.profileId == profileId }
    }
}

class FakePasskeyVerifier : PasskeyVerifier {
    var registration = VerifiedRegistration("credential-1", byteArrayOf(9, 8, 7), 3)
    var nextSignCount = 42L
    var reject = false
    val registrationCeremonies = mutableListOf<PasskeyCeremony>()
    val authenticationCalls = mutableListOf<Triple<PasskeyCeremony, Passkey, PasskeyAssertion>>()

    override fun verifyRegistration(
        ceremony: PasskeyCeremony,
        clientDataJSON: ByteArray,
        attestationObject: ByteArray,
    ): VerifiedRegistration {
        registrationCeremonies += ceremony
        if (reject) throw DomainException.Forbidden("rejected")
        return registration
    }

    override fun verifyAuthentication(
        ceremony: PasskeyCeremony,
        passkey: Passkey,
        assertion: PasskeyAssertion,
    ): Long {
        authenticationCalls += Triple(ceremony, passkey, assertion)
        if (reject) throw DomainException.Forbidden("rejected")
        return nextSignCount
    }
}

class FakeImageStore : ImageStore {
    val images = linkedMapOf<String, Image>()
    val deleted = mutableListOf<String>()

    override fun put(
        key: String,
        image: Image,
    ) {
        images[key] = image
    }

    override fun get(key: String): Image? = images[key]

    override fun delete(key: String) {
        deleted += key
        images.remove(key)
    }
}

val PNG_BYTES = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13)
val JPEG_BYTES = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 16)
val WEBP_BYTES = "RIFF".toByteArray() + byteArrayOf(36, 0, 0, 0) + "WEBPVP8 ".toByteArray()

fun testApp(
    name: String = "Wiki",
    clientId: String = "${name.lowercase()}-ab12c",
    secretHash: String = hashToken("$name-secret"),
    redirectUris: List<String> = listOf("https://${name.lowercase()}.example.com/callback"),
    launchUrl: String? = null,
    imageKey: String? = null,
    at: Instant = Instant.parse("2025-06-01T00:00:00Z"),
): App = App(AppId(Uuid.random()), name, clientId, secretHash, redirectUris, launchUrl, imageKey, at)

class FakeGroupRepo : GroupRepo {
    val groups = linkedMapOf<GroupId, Group>()

    fun add(
        name: String,
        first: ProfileId? = null,
        second: ProfileId? = null,
    ): Group = save(Group(GroupId(Uuid.random()), name, listOfNotNull(first, second).toSet()))

    override fun findAll(): List<Group> = groups.values.toList()

    override fun findById(id: GroupId): Group? = groups[id]

    override fun findByName(name: String): Group? = groups.values.firstOrNull { it.name.lowercase() == name.lowercase() }

    override fun groupsOf(profileId: ProfileId): List<Group> = groups.values.filter { profileId in it.members }

    override fun save(group: Group): Group = group.also { groups[it.id] = it }

    override fun delete(id: GroupId) {
        groups.remove(id)
    }
}

class FakeAppRepo : AppRepo {
    val apps = linkedMapOf<AppId, App>()

    override fun findAll(): List<App> = apps.values.toList()

    override fun findById(id: AppId): App? = apps[id]

    override fun findByClientId(clientId: String): App? = apps.values.firstOrNull { it.clientId == clientId }

    override fun save(app: App): App = app.also { apps[it.id] = it }

    override fun delete(id: AppId) {
        apps.remove(id)
    }
}

class FakeGrantRepo : GrantRepo {
    val grants = linkedMapOf<Pair<GroupId, AppId>, Grant>()
    var sets = 0

    override fun findByGroup(groupId: GroupId): List<Grant> = grants.values.filter { it.groupId == groupId }

    override fun findByApp(appId: AppId): List<Grant> = grants.values.filter { it.appId == appId }

    override fun set(grant: Grant) {
        sets++
        grants[grant.groupId to grant.appId] = grant
    }

    override fun remove(
        groupId: GroupId,
        appId: AppId,
    ) {
        grants.remove(groupId to appId)
    }
}

class FakeAccessTokenRepo : AccessTokenRepo {
    val tokens = linkedMapOf<String, AccessToken>()

    override fun save(token: AccessToken) {
        tokens[token.tokenHash] = token
    }

    override fun find(tokenHash: String): AccessToken? = tokens[tokenHash]

    override fun deleteExpired(now: Instant) {
        tokens.values.removeIf { it.expires <= now }
    }
}

class FakeTokenSigner : TokenSigner {
    val requests = mutableListOf<IdTokenRequest>()

    override fun sign(request: IdTokenRequest): String {
        requests += request
        return "id-token-${requests.size}"
    }

    override fun publicKeys(): List<Map<String, String>> = emptyList()
}
