import { startAuthentication, startRegistration, browserSupportsWebAuthn, browserSupportsWebAuthnAutofill } from '@simplewebauthn/browser';
import type { PublicKeyCredentialCreationOptionsJSON, PublicKeyCredentialRequestOptionsJSON } from '@simplewebauthn/browser';
import { api, type CurrentProfile, type PasskeyRegistered } from '#api';

export async function loginWithPasskey(profileId: string, autofill = false): Promise<CurrentProfile> {
    const res = await api.profiles.getAuthPasskeyLoginOptions(profileId);

    const optionsJSON: PublicKeyCredentialRequestOptionsJSON = {
        challenge: res.challenge,
        timeout: res.timeout,
        rpId: res.rpId,
        userVerification: 'required',
        allowCredentials: (res.allowCredentials ?? []).map((id) => ({ id, type: 'public-key' as const }))
    };

    const response = await startAuthentication({ optionsJSON, useBrowserAutofill: autofill });

    return api.profiles.authPasskeyLoginVerify(profileId, {
        id: response.id,
        rawId: response.rawId,
        type: response.type,
        response: {
            clientDataJSON: response.response.clientDataJSON,
            authenticatorData: response.response.authenticatorData,
            signature: response.response.signature,
            userHandle: response.response.userHandle
        }
    });
}

export async function registerPasskey(): Promise<PasskeyRegistered> {
    const res = await api.session.passkeysOptions();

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

    return api.session.passkeys({
        id: response.id,
        rawId: response.rawId,
        type: response.type,
        response: {
            clientDataJSON: response.response.clientDataJSON,
            attestationObject: response.response.attestationObject
        }
    });
}

export { browserSupportsWebAuthn, browserSupportsWebAuthnAutofill };
