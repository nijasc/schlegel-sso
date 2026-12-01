export type JsonElement = Record<string, unknown>;

export interface PasskeyOptions {
    challenge: string;
    rpId: string;
    timeout: number;
    userVerification: string;
    allowCredentials: string[];
}

export const PasskeyOptions = {
    empty: (): PasskeyOptions => ({
        challenge: '',
        rpId: '',
        timeout: 0,
        userVerification: '',
        allowCredentials: [],
    }),
    bounds: {
        timeout: { required: true },
    },
};

export interface PasskeyVerification {
    id: string;
    rawId: string;
    type: string;
    response: PasskeyVerificationResponse;
    clientExtensionResults?: Record<string, JsonElement>;
    authenticatorAttachment?: string | null;
}

export const PasskeyVerification = {
    empty: (): PasskeyVerification => ({
        id: '',
        rawId: '',
        type: '',
        response: PasskeyVerificationResponse.empty(),
        clientExtensionResults: {},
        authenticatorAttachment: null,
    }),
};

export interface PasskeyVerificationResponse {
    clientDataJSON: string;
    authenticatorData: string;
    signature: string;
    userHandle?: string | null;
}

export const PasskeyVerificationResponse = {
    empty: (): PasskeyVerificationResponse => ({
        clientDataJSON: '',
        authenticatorData: '',
        signature: '',
        userHandle: null,
    }),
};

export interface PasskeyVerifyResult {
    verified: boolean;
}

export const PasskeyVerifyResult = {
    empty: (): PasskeyVerifyResult => ({
        verified: false,
    }),
};

export interface ProfilePreview {
    id: string;
    name: string;
    avatarUrl?: string | null;
}

export const ProfilePreview = {
    empty: (): ProfilePreview => ({
        id: '',
        name: '',
        avatarUrl: null,
    }),
    bounds: {
        name: { autocomplete: 'name' },
    },
};
