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
