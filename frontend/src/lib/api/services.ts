import { ApiError, request, type RequestOptions } from './client.js';
import type { AppDto, AppRequest, AppSecretAnswer, CurrentProfile, GrantDto, GrantRequest, GroupDto, GroupRequest, ImageUpload, IssuedPasswordAnswer, LauncherApp, NameChange, OidcInfo, OwnerRequest, PasskeyInfo, PasskeyOptions, PasskeyRegistration, PasskeyRegistrationOptions, PasskeyVerification, PasswordChange, PasswordSignIn, ProfilePreview, SignInMethodsAnswer, UserRequest, UserSummary } from './types.js';

/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminGetApps = (options?: RequestOptions) => request<AppDto[]>('GET', '/api/admin/apps', { ...options, operation: 'admin.getApps' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminApps = (body: AppRequest, options?: RequestOptions) => request<AppSecretAnswer>('POST', '/api/admin/apps', { ...options, body, operation: 'admin.apps' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminGetAppsOidc = (options?: RequestOptions) => request<OidcInfo>('GET', '/api/admin/apps/oidc', { ...options, operation: 'admin.getAppsOidc' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminPutApps = (id: string | number, body: AppRequest, options?: RequestOptions) => request<AppDto>('PUT', `/api/admin/apps/${encodeURIComponent(id)}`, { ...options, body, operation: 'admin.putApps' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminDeleteApps = (id: string | number, options?: RequestOptions) => request<void>('DELETE', `/api/admin/apps/${encodeURIComponent(id)}`, { ...options, operation: 'admin.deleteApps' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminPutAppsImage = (id: string | number, body: ImageUpload, options?: RequestOptions) => request<AppDto>('PUT', `/api/admin/apps/${encodeURIComponent(id)}/image`, { ...options, body, operation: 'admin.putAppsImage' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminDeleteAppsImage = (id: string | number, options?: RequestOptions) => request<AppDto>('DELETE', `/api/admin/apps/${encodeURIComponent(id)}/image`, { ...options, operation: 'admin.deleteAppsImage' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminAppsSecret = (id: string | number, options?: RequestOptions) => request<AppSecretAnswer>('POST', `/api/admin/apps/${encodeURIComponent(id)}/secret`, { ...options, operation: 'admin.appsSecret' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminGetGroups = (options?: RequestOptions) => request<GroupDto[]>('GET', '/api/admin/groups', { ...options, operation: 'admin.getGroups' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminGroups = (body: GroupRequest, options?: RequestOptions) => request<GroupDto>('POST', '/api/admin/groups', { ...options, body, operation: 'admin.groups' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminPutGroups = (id: string | number, body: GroupRequest, options?: RequestOptions) => request<GroupDto>('PUT', `/api/admin/groups/${encodeURIComponent(id)}`, { ...options, body, operation: 'admin.putGroups' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminDeleteGroups = (id: string | number, options?: RequestOptions) => request<void>('DELETE', `/api/admin/groups/${encodeURIComponent(id)}`, { ...options, operation: 'admin.deleteGroups' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminGetGroupsGrants = (id: string | number, options?: RequestOptions) => request<GrantDto[]>('GET', `/api/admin/groups/${encodeURIComponent(id)}/grants`, { ...options, operation: 'admin.getGroupsGrants' });
/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const adminPutGroupsGrants = (id: string | number, appId: string | number, body: GrantRequest, options?: RequestOptions) => request<void>('PUT', `/api/admin/groups/${encodeURIComponent(id)}/grants/${encodeURIComponent(appId)}`, { ...options, body, operation: 'admin.putGroupsGrants' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const adminGetUsers = (options?: RequestOptions) => request<UserSummary[]>('GET', '/api/admin/users', { ...options, operation: 'admin.getUsers' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const adminUsers = (body: UserRequest, options?: RequestOptions) => request<IssuedPasswordAnswer>('POST', '/api/admin/users', { ...options, body, operation: 'admin.users' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const adminPutUsers = (id: string | number, body: UserRequest, options?: RequestOptions) => request<UserSummary>('PUT', `/api/admin/users/${encodeURIComponent(id)}`, { ...options, body, operation: 'admin.putUsers' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const adminDeleteUsers = (id: string | number, options?: RequestOptions) => request<void>('DELETE', `/api/admin/users/${encodeURIComponent(id)}`, { ...options, operation: 'admin.deleteUsers' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const adminUsersReset = (id: string | number, options?: RequestOptions) => request<IssuedPasswordAnswer>('POST', `/api/admin/users/${encodeURIComponent(id)}/reset`, { ...options, operation: 'admin.usersReset' });

export const admin = {
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    getApps: adminGetApps,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    apps: adminApps,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    getAppsOidc: adminGetAppsOidc,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    putApps: adminPutApps,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    deleteApps: adminDeleteApps,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    putAppsImage: adminPutAppsImage,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    deleteAppsImage: adminDeleteAppsImage,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    appsSecret: adminAppsSecret,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    getGroups: adminGetGroups,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    groups: adminGroups,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    putGroups: adminPutGroups,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    deleteGroups: adminDeleteGroups,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    getGroupsGrants: adminGetGroupsGrants,
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    putGroupsGrants: adminPutGroupsGrants,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    getUsers: adminGetUsers,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    users: adminUsers,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    putUsers: adminPutUsers,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    deleteUsers: adminDeleteUsers,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    usersReset: adminUsersReset,
};

/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const appsGetImage = (id: string | number, options?: RequestOptions) => request<unknown>('GET', `/api/apps/${encodeURIComponent(id)}/image`, { ...options, operation: 'apps.getImage' });

export const apps = {
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    getImage: appsGetImage,
};

/** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
export const meGetApps = (options?: RequestOptions) => request<LauncherApp[]>('GET', '/api/me/apps', { ...options, operation: 'me.getApps' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const mePutAvatar = (body: ImageUpload, options?: RequestOptions) => request<CurrentProfile>('PUT', '/api/me/avatar', { ...options, body, operation: 'me.putAvatar' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const meDeleteAvatar = (options?: RequestOptions) => request<CurrentProfile>('DELETE', '/api/me/avatar', { ...options, operation: 'me.deleteAvatar' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const mePutName = (body: NameChange, options?: RequestOptions) => request<CurrentProfile>('PUT', '/api/me/name', { ...options, body, operation: 'me.putName' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const meGetPasskeys = (options?: RequestOptions) => request<PasskeyInfo[]>('GET', '/api/me/passkeys', { ...options, operation: 'me.getPasskeys' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const mePasskeys = (body: PasskeyRegistration, options?: RequestOptions) => request<PasskeyInfo>('POST', '/api/me/passkeys', { ...options, body, operation: 'me.passkeys' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const mePasskeysOptions = (options?: RequestOptions) => request<PasskeyRegistrationOptions>('POST', '/api/me/passkeys/options', { ...options, operation: 'me.passkeysOptions' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const meDeletePasskeys = (credentialId: string | number, options?: RequestOptions) => request<void>('DELETE', `/api/me/passkeys/${encodeURIComponent(credentialId)}`, { ...options, operation: 'me.deletePasskeys' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const mePutPassword = (body: PasswordChange, options?: RequestOptions) => request<CurrentProfile>('PUT', '/api/me/password', { ...options, body, operation: 'me.putPassword' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const meSetup = (body: NameChange, options?: RequestOptions) => request<CurrentProfile>('POST', '/api/me/setup', { ...options, body, operation: 'me.setup' });

export const me = {
    /** @see dev/nilsschlegel/sso/api/access/AccessApi.kt */
    getApps: meGetApps,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    putAvatar: mePutAvatar,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    deleteAvatar: meDeleteAvatar,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    putName: mePutName,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    getPasskeys: meGetPasskeys,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    passkeys: mePasskeys,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    passkeysOptions: mePasskeysOptions,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    deletePasskeys: meDeletePasskeys,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    putPassword: mePutPassword,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    setup: meSetup,
};

/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesList = (options?: RequestOptions) => request<ProfilePreview[]>('GET', '/api/profiles', { ...options, operation: 'profiles.list' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesCreate = (body: OwnerRequest, options?: RequestOptions) => request<CurrentProfile>('POST', '/api/profiles', { ...options, body, operation: 'profiles.create' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesGet = (id: string | number, options?: RequestOptions) => request<ProfilePreview>('GET', `/api/profiles/${encodeURIComponent(id)}`, { ...options, operation: 'profiles.get' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesGetAuthMethod = (id: string | number, options?: RequestOptions) => request<SignInMethodsAnswer>('GET', `/api/profiles/${encodeURIComponent(id)}/auth/method`, { ...options, operation: 'profiles.getAuthMethod' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesGetAuthPasskeyLoginOptions = (id: string | number, options?: RequestOptions) => request<PasskeyOptions>('GET', `/api/profiles/${encodeURIComponent(id)}/auth/passkey/login/options`, { ...options, operation: 'profiles.getAuthPasskeyLoginOptions' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesAuthPasskeyLoginVerify = (id: string | number, body: PasskeyVerification, options?: RequestOptions) => request<CurrentProfile>('POST', `/api/profiles/${encodeURIComponent(id)}/auth/passkey/login/verify`, { ...options, body, operation: 'profiles.authPasskeyLoginVerify' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesAuthPassword = (id: string | number, body: PasswordSignIn, options?: RequestOptions) => request<CurrentProfile>('POST', `/api/profiles/${encodeURIComponent(id)}/auth/password`, { ...options, body, operation: 'profiles.authPassword' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesGetAvatar = (id: string | number, options?: RequestOptions) => request<unknown>('GET', `/api/profiles/${encodeURIComponent(id)}/avatar`, { ...options, operation: 'profiles.getAvatar' });

export const profiles = {
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    list: profilesList,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    create: profilesCreate,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    get: profilesGet,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    getAuthMethod: profilesGetAuthMethod,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    getAuthPasskeyLoginOptions: profilesGetAuthPasskeyLoginOptions,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    authPasskeyLoginVerify: profilesAuthPasskeyLoginVerify,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    authPassword: profilesAuthPassword,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    getAvatar: profilesGetAvatar,
};

/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const sessionDelete = (options?: RequestOptions) => request<void>('DELETE', '/api/session', { ...options, operation: 'session.delete' });

export const session = {
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    delete: sessionDelete,
};

export interface ApiErrors {
}

const errorStatuses: Record<string, number[]> = {
};

export function isApiError<K extends keyof ApiErrors>(error: unknown, operation: K): error is ApiError<ApiErrors[K]> {
    return error instanceof ApiError && error.operation === operation && (errorStatuses[operation] ?? []).includes(error.status);
}

export const api = { admin, apps, me, profiles, session };

function bindFetch<T extends object>(target: T, fetch: typeof globalThis.fetch): T {
    const bound: Record<string, unknown> = {};
    for (const [key, value] of Object.entries(target)) {
        if (typeof value !== 'function') {
            bound[key] = bindFetch(value as object, fetch);
            continue;
        }
        const arity = value.length;
        bound[key] = (...args: unknown[]) => {
            const padded = args.slice(0, arity);
            padded.length = arity;
            padded[arity - 1] = { fetch, ...(padded[arity - 1] as RequestOptions | undefined) };
            return value(...padded);
        };
    }
    return bound as T;
}

export function apiWith(event: { fetch: typeof globalThis.fetch }): typeof api {
    return bindFetch(api, event.fetch);
}
