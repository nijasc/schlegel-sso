export interface CurrentProfile {
    id: string;
    name: string;
    email: string;
    avatarUrl?: string | null;
    admin: boolean;
}

export const CurrentProfile = {
    empty: (): CurrentProfile => ({
        id: '',
        name: '',
        email: '',
        avatarUrl: null,
        admin: false,
    }),
    bounds: {
        name: { autocomplete: 'name' },
        email: { autocomplete: 'email', type: 'email' },
    },
};

export type JsonElement = Record<string, unknown>;

export const Method = {
    PASSWORD: 'PASSWORD',
    PASSKEY: 'PASSKEY',
} as const;

export type Method = (typeof Method)[keyof typeof Method];

export const MethodLength = { min: 7, max: 8 } as const;

export interface PasskeyAttestationResponse {
    clientDataJSON: string;
    attestationObject: string;
}

export const PasskeyAttestationResponse = {
    empty: (): PasskeyAttestationResponse => ({
        clientDataJSON: '',
        attestationObject: '',
    }),
};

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

export interface PasskeyRegistered {
    credentialId: string;
}

export const PasskeyRegistered = {
    empty: (): PasskeyRegistered => ({
        credentialId: '',
    }),
};

export interface PasskeyRegistration {
    id: string;
    rawId: string;
    type: string;
    response: PasskeyAttestationResponse;
}

export const PasskeyRegistration = {
    empty: (): PasskeyRegistration => ({
        id: '',
        rawId: '',
        type: '',
        response: PasskeyAttestationResponse.empty(),
    }),
};

export interface PasskeyRegistrationOptions {
    challenge: string;
    rpId: string;
    rpName: string;
    userId: string;
    userName: string;
    userDisplayName: string;
    algorithms: number[];
    timeout: number;
    excludeCredentials: string[];
}

export const PasskeyRegistrationOptions = {
    empty: (): PasskeyRegistrationOptions => ({
        challenge: '',
        rpId: '',
        rpName: '',
        userId: '',
        userName: '',
        userDisplayName: '',
        algorithms: [],
        timeout: 0,
        excludeCredentials: [],
    }),
    bounds: {
        userName: { autocomplete: 'username' },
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

export interface PasswordSignIn {
    password: string;
}

export const PasswordSignIn = {
    empty: (): PasswordSignIn => ({
        password: '',
    }),
    bounds: {
        password: { autocomplete: 'current-password', type: 'password' },
    },
};

export interface ProfilePreview {
    id: string;
    name: string;
    avatarUrl?: string | null;
    admin: boolean;
}

export const ProfilePreview = {
    empty: (): ProfilePreview => ({
        id: '',
        name: '',
        avatarUrl: null,
        admin: false,
    }),
    bounds: {
        name: { autocomplete: 'name' },
    },
};

export interface ProfileRequest {
    name: string;
    email: string;
    avatarUrl?: string | null;
    password: string;
}

export const ProfileRequest = {
    empty: (): ProfileRequest => ({
        name: '',
        email: '',
        avatarUrl: null,
        password: '',
    }),
    bounds: {
        name: { required: true, minlength: 3, maxlength: 64, autocomplete: 'name' },
        email: { autocomplete: 'email', type: 'email' },
        avatarUrl: { autocomplete: 'url', type: 'url' },
        password: { autocomplete: 'new-password', type: 'password' },
    },
    validate: (value: ProfileRequest): Record<string, string[]> => {
        const errors: Record<string, string[]> = {};
        if (typeof value.name === 'string') {
            const length = [...value.name].length;
            if (length < 3) addError(errors, 'name', 'Must be at least 3 characters.');
            if (length > 64) addError(errors, 'name', 'Must be at most 64 characters.');
        }
        if (typeof value.email === 'string') {
            if (!(matches('^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$', value.email))) addError(errors, 'email', 'Must be an email address, such as name@example.com.');
        }
        if (typeof value.avatarUrl === 'string') {
            if (!(matches('^https?://[^\\s/?#.]+\\.[^\\s]+$', value.avatarUrl))) addError(errors, 'avatarUrl', 'Must be a web address that starts with http:// or https://.');
        }
        if (typeof value.password === 'string') {
            if (!(matches('^[\\s\\S]{10,}$', value.password) && matches('[a-z]', value.password) && matches('[A-Z]', value.password) && matches('[0-9]', value.password))) addError(errors, 'password', 'Must have at least 10 characters, a lowercase letter, an uppercase letter and a digit.');
        }
        return errors;
    },
};

export interface SignInMethodAnswer {
    method: Method;
}

export const SignInMethodAnswer = {
    empty: (): SignInMethodAnswer => ({
        method: 'PASSWORD',
    }),
};

export type CurrentUser = CurrentProfile;

function addError(errors: Record<string, string[]>, field: string, message: string): void {
    (errors[field] ??= []).push(message);
}

function matches(pattern: string, text: string): boolean {
    try {
        return new RegExp(pattern, 'u').test(text);
    } catch {
        return true;
    }
}
