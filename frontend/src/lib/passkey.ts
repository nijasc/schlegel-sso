import { startAuthentication, browserSupportsWebAuthnAutofill } from '@simplewebauthn/browser';
import type { PublicKeyCredentialRequestOptionsJSON } from '@simplewebauthn/browser';
import { api, type PasskeyVerification } from '#api';

export async function loginWithPasskey(profileId: string, autofill = false) {
    const res = await api.profiles.getAuthPasskeyLoginOptions(profileId);

    const optionsJSON: PublicKeyCredentialRequestOptionsJSON = {
        challenge: res.challenge,
        timeout: res.timeout,
        rpId: res.rpId,
        allowCredentials: (res.allowCredentials ?? []).map((id) => ({ id, type: 'public-key' as const }))
    };

    const response = await startAuthentication({ optionsJSON, useBrowserAutofill: autofill });

    const responseDto: PasskeyVerification = {
        id: response.id,
        rawId: response.rawId,
        type: response.type,
        response: response.response
    };

    return api.profiles.authPasskeyLoginVerify(profileId, responseDto);
}

export { browserSupportsWebAuthnAutofill };
