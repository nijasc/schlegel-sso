package dev.nilsschlegel.sso

import dev.nilsschlegel.sso.api.access.AccessFeature
import dev.nilsschlegel.sso.api.access.OidcFeature
import dev.nilsschlegel.sso.api.profile.ProfileFeature
import dev.nilsschlegel.sso.app.access.AuthorizationCodes
import dev.nilsschlegel.sso.app.access.Authorize
import dev.nilsschlegel.sso.app.access.CheckAuthorization
import dev.nilsschlegel.sso.app.access.ClaimsBuilder
import dev.nilsschlegel.sso.app.access.CreateApp
import dev.nilsschlegel.sso.app.access.CreateGroup
import dev.nilsschlegel.sso.app.access.DeleteApp
import dev.nilsschlegel.sso.app.access.DeleteGroup
import dev.nilsschlegel.sso.app.access.ExchangeCode
import dev.nilsschlegel.sso.app.access.GetAppImage
import dev.nilsschlegel.sso.app.access.GetUserInfo
import dev.nilsschlegel.sso.app.access.ListApps
import dev.nilsschlegel.sso.app.access.ListGrants
import dev.nilsschlegel.sso.app.access.ListGroups
import dev.nilsschlegel.sso.app.access.ListLaunchableApps
import dev.nilsschlegel.sso.app.access.RemoveAppImage
import dev.nilsschlegel.sso.app.access.RotateAppSecret
import dev.nilsschlegel.sso.app.access.SetAppImage
import dev.nilsschlegel.sso.app.access.SetGrant
import dev.nilsschlegel.sso.app.access.UpdateApp
import dev.nilsschlegel.sso.app.access.UpdateGroup
import dev.nilsschlegel.sso.app.profile.ChangePassword
import dev.nilsschlegel.sso.app.profile.CompleteSetup
import dev.nilsschlegel.sso.app.profile.CreateOwner
import dev.nilsschlegel.sso.app.profile.CreateUser
import dev.nilsschlegel.sso.app.profile.DeleteUser
import dev.nilsschlegel.sso.app.profile.EndSession
import dev.nilsschlegel.sso.app.profile.FinishPasskeyRegistration
import dev.nilsschlegel.sso.app.profile.FinishPasskeySignIn
import dev.nilsschlegel.sso.app.profile.GetAvatar
import dev.nilsschlegel.sso.app.profile.GetProfile
import dev.nilsschlegel.sso.app.profile.GetSignInMethods
import dev.nilsschlegel.sso.app.profile.ListPasskeys
import dev.nilsschlegel.sso.app.profile.ListProfiles
import dev.nilsschlegel.sso.app.profile.ListUsers
import dev.nilsschlegel.sso.app.profile.PasskeyChallenges
import dev.nilsschlegel.sso.app.profile.RefreshSession
import dev.nilsschlegel.sso.app.profile.RemoveAvatar
import dev.nilsschlegel.sso.app.profile.RemovePasskey
import dev.nilsschlegel.sso.app.profile.RenameProfile
import dev.nilsschlegel.sso.app.profile.ResetUser
import dev.nilsschlegel.sso.app.profile.ResolveSession
import dev.nilsschlegel.sso.app.profile.SetAvatar
import dev.nilsschlegel.sso.app.profile.SignInWithPassword
import dev.nilsschlegel.sso.app.profile.StartPasskeyRegistration
import dev.nilsschlegel.sso.app.profile.StartPasskeySignIn
import dev.nilsschlegel.sso.app.profile.StartSession
import dev.nilsschlegel.sso.app.profile.UpdateUser
import dev.nilsschlegel.sso.domain.ImageStore
import dev.nilsschlegel.sso.domain.ProfileRepo
import dev.nilsschlegel.sso.domain.access.AccessTokenRepo
import dev.nilsschlegel.sso.domain.access.AppRepo
import dev.nilsschlegel.sso.domain.access.GrantRepo
import dev.nilsschlegel.sso.domain.access.GroupRepo
import dev.nilsschlegel.sso.domain.access.TokenSigner
import dev.nilsschlegel.sso.domain.profile.PasskeyRepo
import dev.nilsschlegel.sso.domain.profile.PasskeyVerifier
import dev.nilsschlegel.sso.domain.profile.SessionRepo
import dev.nilsschlegel.sso.infrastructure.access.AccessTokenRepoImpl
import dev.nilsschlegel.sso.infrastructure.access.AppRepoImpl
import dev.nilsschlegel.sso.infrastructure.access.DatabaseSigningKeySource
import dev.nilsschlegel.sso.infrastructure.access.GrantRepoImpl
import dev.nilsschlegel.sso.infrastructure.access.GroupRepoImpl
import dev.nilsschlegel.sso.infrastructure.access.JwtTokenSigner
import dev.nilsschlegel.sso.infrastructure.profile.PasskeyRepoImpl
import dev.nilsschlegel.sso.infrastructure.profile.ProfileRepoImpl
import dev.nilsschlegel.sso.infrastructure.profile.S3AvatarStore
import dev.nilsschlegel.sso.infrastructure.profile.S3Settings
import dev.nilsschlegel.sso.infrastructure.profile.SessionRepoImpl
import dev.nilsschlegel.sso.infrastructure.profile.WebAuthnPasskeyVerifier

class Wiring(
    profileRepo: ProfileRepo,
    sessionRepo: SessionRepo,
    passkeyRepo: PasskeyRepo,
    passkeyVerifier: PasskeyVerifier,
    imageStore: ImageStore,
    groupRepo: GroupRepo,
    appRepo: AppRepo,
    grantRepo: GrantRepo,
    tokenRepo: AccessTokenRepo,
    signer: TokenSigner,
) {
    val resolveSession = ResolveSession(sessionRepo, profileRepo)
    val refreshSession = RefreshSession(sessionRepo)
    val endSession = EndSession(sessionRepo)

    private val startSession = StartSession(sessionRepo)
    private val challenges = PasskeyChallenges()

    val profile =
        ProfileFeature(
            listProfiles = ListProfiles(profileRepo),
            getProfile = GetProfile(profileRepo),
            getAvatar = GetAvatar(profileRepo, imageStore),
            createOwner = CreateOwner(profileRepo),
            startSession = startSession,
            getSignInMethods = GetSignInMethods(profileRepo, passkeyRepo),
            signInWithPassword = SignInWithPassword(profileRepo, passkeyRepo, startSession),
            startPasskeySignIn = StartPasskeySignIn(profileRepo, passkeyRepo, challenges),
            finishPasskeySignIn = FinishPasskeySignIn(profileRepo, passkeyRepo, passkeyVerifier, challenges, startSession),
            startPasskeyRegistration = StartPasskeyRegistration(passkeyRepo, challenges),
            finishPasskeyRegistration = FinishPasskeyRegistration(profileRepo, passkeyRepo, passkeyVerifier, challenges),
            listPasskeys = ListPasskeys(passkeyRepo),
            removePasskey = RemovePasskey(passkeyRepo),
            completeSetup = CompleteSetup(profileRepo, passkeyRepo),
            renameProfile = RenameProfile(profileRepo),
            changePassword = ChangePassword(profileRepo),
            setAvatar = SetAvatar(profileRepo, imageStore),
            removeAvatar = RemoveAvatar(profileRepo, imageStore),
            listUsers = ListUsers(profileRepo, passkeyRepo),
            createUser = CreateUser(profileRepo),
            updateUser = UpdateUser(profileRepo, passkeyRepo),
            resetUser = ResetUser(profileRepo, passkeyRepo, sessionRepo),
            deleteUser = DeleteUser(profileRepo, imageStore),
        )

    private val claims = ClaimsBuilder(groupRepo, grantRepo)
    private val codes = AuthorizationCodes()

    val access =
        AccessFeature(
            listGroups = ListGroups(groupRepo),
            createGroup = CreateGroup(groupRepo),
            updateGroup = UpdateGroup(groupRepo, profileRepo),
            deleteGroup = DeleteGroup(groupRepo),
            listApps = ListApps(appRepo),
            createApp = CreateApp(appRepo),
            updateApp = UpdateApp(appRepo),
            rotateAppSecret = RotateAppSecret(appRepo),
            deleteApp = DeleteApp(appRepo, imageStore),
            setAppImage = SetAppImage(appRepo, imageStore),
            removeAppImage = RemoveAppImage(appRepo, imageStore),
            getAppImage = GetAppImage(appRepo, imageStore),
            listLaunchableApps = ListLaunchableApps(appRepo, claims),
            listGrants = ListGrants(groupRepo, grantRepo),
            setGrant = SetGrant(groupRepo, appRepo, grantRepo),
        )

    val oidc =
        OidcFeature(
            checkAuthorization = CheckAuthorization(appRepo),
            authorize = Authorize(claims, codes),
            exchangeCode = ExchangeCode(appRepo, profileRepo, claims, codes, tokenRepo, signer),
            getUserInfo = GetUserInfo(tokenRepo, appRepo, profileRepo, claims),
            signer = signer,
        )

    companion object {
        fun exposed(storage: S3AvatarStore): Wiring =
            Wiring(
                profileRepo = ProfileRepoImpl(),
                sessionRepo = SessionRepoImpl(),
                passkeyRepo = PasskeyRepoImpl(),
                passkeyVerifier = WebAuthnPasskeyVerifier(),
                imageStore = storage,
                groupRepo = GroupRepoImpl(),
                appRepo = AppRepoImpl(),
                grantRepo = GrantRepoImpl(),
                tokenRepo = AccessTokenRepoImpl(),
                signer = JwtTokenSigner(DatabaseSigningKeySource()),
            )

        fun exposed(settings: S3Settings): Wiring = exposed(S3AvatarStore(settings))
    }
}
