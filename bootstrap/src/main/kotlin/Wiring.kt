package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.app.profile.CreateProfile
import dev.nilsschlegel.sso.api.profile.AuthUseCases
import dev.nilsschlegel.sso.app.profile.EndSession
import dev.nilsschlegel.sso.app.profile.FinishPasskeyRegistration
import dev.nilsschlegel.sso.app.profile.FinishPasskeySignIn
import dev.nilsschlegel.sso.app.profile.PasskeyChallenges
import dev.nilsschlegel.sso.app.profile.StartPasskeyRegistration
import dev.nilsschlegel.sso.app.profile.StartPasskeySignIn
import dev.nilsschlegel.sso.app.profile.GetAllProfiles
import dev.nilsschlegel.sso.app.profile.GetProfileById
import dev.nilsschlegel.sso.app.profile.GetSignInMethod
import dev.nilsschlegel.sso.app.profile.RefreshSession
import dev.nilsschlegel.sso.app.profile.ResolveSession
import dev.nilsschlegel.sso.app.profile.SignInWithPassword
import dev.nilsschlegel.sso.app.profile.StartSession
import dev.nilsschlegel.sso.domain.profile.PasskeyRepo
import dev.nilsschlegel.sso.domain.profile.PasskeyVerifier
import dev.nilsschlegel.sso.domain.profile.ProfileRepo
import dev.nilsschlegel.sso.domain.profile.SessionRepo
import dev.nilsschlegel.sso.infrastructure.profile.PasskeyRepoImpl
import dev.nilsschlegel.sso.infrastructure.profile.ProfileRepoImpl
import dev.nilsschlegel.sso.infrastructure.profile.SessionRepoImpl
import dev.nilsschlegel.sso.infrastructure.profile.WebAuthnPasskeyVerifier

class Wiring(
    profileRepo: ProfileRepo,
    sessionRepo: SessionRepo,
    passkeyRepo: PasskeyRepo,
    passkeyVerifier: PasskeyVerifier,
) {
    val getAllProfiles: GetAllProfiles = GetAllProfiles(profileRepo)
    val getProfileById: GetProfileById = GetProfileById(profileRepo)
    val createProfile: CreateProfile = CreateProfile(profileRepo)

    val getSignInMethod: GetSignInMethod = GetSignInMethod(profileRepo, passkeyRepo)
    val startSession: StartSession = StartSession(sessionRepo)
    val signInWithPassword: SignInWithPassword = SignInWithPassword(profileRepo, passkeyRepo, startSession)
    val resolveSession: ResolveSession = ResolveSession(sessionRepo, profileRepo)
    val refreshSession: RefreshSession = RefreshSession(sessionRepo)
    val endSession: EndSession = EndSession(sessionRepo)

    private val passkeyChallenges = PasskeyChallenges()
    val auth: AuthUseCases =
        AuthUseCases(
            getSignInMethod = getSignInMethod,
            signInWithPassword = signInWithPassword,
            startPasskeySignIn = StartPasskeySignIn(profileRepo, passkeyRepo, passkeyChallenges),
            finishPasskeySignIn = FinishPasskeySignIn(profileRepo, passkeyRepo, passkeyVerifier, passkeyChallenges, startSession),
            startPasskeyRegistration = StartPasskeyRegistration(passkeyRepo, passkeyChallenges),
            finishPasskeyRegistration = FinishPasskeyRegistration(passkeyRepo, passkeyVerifier, passkeyChallenges),
        )

    companion object {
        fun exposed(): Wiring =
            Wiring(
                profileRepo = ProfileRepoImpl(),
                sessionRepo = SessionRepoImpl(),
                passkeyRepo = PasskeyRepoImpl(),
                passkeyVerifier = WebAuthnPasskeyVerifier(),
            )
    }
}
