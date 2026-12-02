import { ApiError, request, type RequestOptions } from './client.js';
import type { CurrentProfile, PasskeyOptions, PasskeyRegistered, PasskeyRegistration, PasskeyRegistrationOptions, PasskeyVerification, PasswordSignIn, ProfilePreview, ProfileRequest, SignInMethodAnswer } from './types.js';

/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesList = (options?: RequestOptions) => request<ProfilePreview[]>('GET', '/api/profiles', { ...options, operation: 'profiles.list' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesCreate = (body: ProfileRequest, options?: RequestOptions) => request<ProfilePreview>('POST', '/api/profiles', { ...options, body, operation: 'profiles.create' });
/** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
export const profilesGet = (id: string | number, options?: RequestOptions) => request<ProfilePreview>('GET', `/api/profiles/${encodeURIComponent(id)}`, { ...options, operation: 'profiles.get' });
/** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
export const profilesGetAuthMethod = (id: string | number, options?: RequestOptions) => request<SignInMethodAnswer>('GET', `/api/profiles/${encodeURIComponent(id)}/auth/method`, { ...options, operation: 'profiles.getAuthMethod' });
/** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
export const profilesGetAuthPasskeyLoginOptions = (id: string | number, options?: RequestOptions) => request<PasskeyOptions>('GET', `/api/profiles/${encodeURIComponent(id)}/auth/passkey/login/options`, { ...options, operation: 'profiles.getAuthPasskeyLoginOptions' });
/** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
export const profilesAuthPasskeyLoginVerify = (id: string | number, body: PasskeyVerification, options?: RequestOptions) => request<CurrentProfile>('POST', `/api/profiles/${encodeURIComponent(id)}/auth/passkey/login/verify`, { ...options, body, operation: 'profiles.authPasskeyLoginVerify' });
/** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
export const profilesAuthPassword = (id: string | number, body: PasswordSignIn, options?: RequestOptions) => request<CurrentProfile>('POST', `/api/profiles/${encodeURIComponent(id)}/auth/password`, { ...options, body, operation: 'profiles.authPassword' });

export const profiles = {
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    list: profilesList,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    create: profilesCreate,
    /** @see dev/nilsschlegel/sso/api/profile/ProfileApi.kt */
    get: profilesGet,
    /** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
    getAuthMethod: profilesGetAuthMethod,
    /** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
    getAuthPasskeyLoginOptions: profilesGetAuthPasskeyLoginOptions,
    /** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
    authPasskeyLoginVerify: profilesAuthPasskeyLoginVerify,
    /** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
    authPassword: profilesAuthPassword,
};

/** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
export const sessionDelete = (options?: RequestOptions) => request<void>('DELETE', '/api/session', { ...options, operation: 'session.delete' });
/** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
export const sessionPasskeys = (body: PasskeyRegistration, options?: RequestOptions) => request<PasskeyRegistered>('POST', '/api/session/passkeys', { ...options, body, operation: 'session.passkeys' });
/** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
export const sessionPasskeysOptions = (options?: RequestOptions) => request<PasskeyRegistrationOptions>('POST', '/api/session/passkeys/options', { ...options, operation: 'session.passkeysOptions' });

export const session = {
    /** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
    delete: sessionDelete,
    /** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
    passkeys: sessionPasskeys,
    /** @see dev/nilsschlegel/sso/api/profile/AuthApi.kt */
    passkeysOptions: sessionPasskeysOptions,
};

export interface ApiErrors {
}

const errorStatuses: Record<string, number[]> = {
};

export function isApiError<K extends keyof ApiErrors>(error: unknown, operation: K): error is ApiError<ApiErrors[K]> {
    return error instanceof ApiError && error.operation === operation && (errorStatuses[operation] ?? []).includes(error.status);
}

export const api = { profiles, session };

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
