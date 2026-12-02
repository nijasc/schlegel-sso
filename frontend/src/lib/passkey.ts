import { startAuthentication, startRegistration, browserSupportsWebAuthn } from '@simplewebauthn/browser';
import type {
    PublicKeyCredentialCreationOptionsJSON,
    PublicKeyCredentialRequestOptionsJSON
} from '@simplewebauthn/browser';
import { api, type CurrentProfile, type PasskeyInfo } from '#api';

export async function loginWithPasskey(profileId: string): Promise<CurrentProfile> {
    const res = await api.profiles.getAuthPasskeyLoginOptions(profileId, { silent: true });

    const optionsJSON: PublicKeyCredentialRequestOptionsJSON = {
        challenge: res.challenge,
        timeout: res.timeout,
        rpId: res.rpId,
        userVerification: 'required',
        allowCredentials: res.allowCredentials.map((id) => ({ id, type: 'public-key' as const }))
    };

    const response = await startAuthentication({ optionsJSON });

    return api.profiles.authPasskeyLoginVerify(
        profileId,
        {
            id: response.id,
            rawId: response.rawId,
            type: response.type,
            response: {
                clientDataJSON: response.response.clientDataJSON,
                authenticatorData: response.response.authenticatorData,
                signature: response.response.signature,
                userHandle: response.response.userHandle
            }
        },
        { silent: true }
    );
}

export async function registerPasskey(): Promise<PasskeyInfo> {
    const res = await api.me.passkeysOptions({ silent: true });

    const optionsJSON: PublicKeyCredentialCreationOptionsJSON = {
        challenge: res.challenge,
        rp: { id: res.rpId, name: res.rpName },
        user: { id: res.userId, name: res.userName, displayName: res.userDisplayName },
        pubKeyCredParams: res.algorithms.map((alg) => ({ alg, type: 'public-key' as const })),
        timeout: res.timeout,
        excludeCredentials: res.excludeCredentials.map((id) => ({ id, type: 'public-key' as const })),
        authenticatorSelection: { residentKey: 'preferred', userVerification: 'required' },
        attestation: 'none'
    };

    const response = await startRegistration({ optionsJSON });

    return api.me.passkeys(
        {
            id: response.id,
            rawId: response.rawId,
            type: response.type,
            response: {
                clientDataJSON: response.response.clientDataJSON,
                attestationObject: response.response.attestationObject
            }
        },
        { silent: true }
    );
}

export function passkeyError(error: unknown, fallback: string): string {
    if (error instanceof DOMException && error.name === 'NotAllowedError') return 'The passkey prompt was cancelled.';
    if (error instanceof DOMException && error.name === 'InvalidStateError')
        return 'This device already has a passkey for you.';
    const body = (error as { body?: { message?: unknown } })?.body;
    if (typeof body?.message === 'string') return body.message;
    return fallback;
}

export { browserSupportsWebAuthn };
