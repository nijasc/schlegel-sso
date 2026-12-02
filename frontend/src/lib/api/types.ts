declare const iso: unique symbol;

const pad = (value: number, width = 2) => String(value).padStart(width, '0');

export type IsoDate = string & { readonly [iso]: 'date' };

export const IsoDate = {
    parse: (value: IsoDate): Date => {
        const [year, month, day] = value.split('-').map(Number);
        const date = new Date(year, month - 1, day);
        date.setFullYear(year);
        return date;
    },
    from: (date: Date): IsoDate => `${pad(date.getFullYear(), 4)}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}` as IsoDate,
    today: (): IsoDate => IsoDate.from(new Date()),
};

export type IsoTime = string & { readonly [iso]: 'time' };

export const IsoTime = {
    from: (date: Date): IsoTime => `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}` as IsoTime,
};

export type IsoDateTime = string & { readonly [iso]: 'date-time' };

export const IsoDateTime = {
    parse: (value: IsoDateTime): Date => new Date(value),
    from: (date: Date): IsoDateTime => date.toISOString() as IsoDateTime,
    fromLocal: (date: Date): IsoDateTime => `${IsoDate.from(date)}T${IsoTime.from(date)}` as IsoDateTime,
    now: (): IsoDateTime => IsoDateTime.from(new Date()),
};

export interface AppDto {
    id: string;
    name: string;
    clientId: string;
    redirectUris: string[];
    launchUrl?: string | null;
    imageUrl?: string | null;
    createdAt: IsoDateTime;
}

export const AppDto = {
    empty: (): AppDto => ({
        id: '',
        name: '',
        clientId: '',
        redirectUris: [],
        launchUrl: null,
        imageUrl: null,
        createdAt: '' as IsoDateTime,
    }),
    bounds: {
        name: { autocomplete: 'name' },
    },
};

export interface AppRequest {
    name: string;
    redirectUris: string[];
    launchUrl?: string | null;
}

export const AppRequest = {
    empty: (): AppRequest => ({
        name: '',
        redirectUris: [],
        launchUrl: null,
    }),
    bounds: {
        name: { required: true, minlength: 1, maxlength: 64, autocomplete: 'name' },
    },
    validate: (value: AppRequest): Record<string, string[]> => {
        const errors: Record<string, string[]> = {};
        if (typeof value.name === 'string') {
            const length = [...value.name].length;
            if (length < 1) addError(errors, 'name', 'Must be at least 1 character.');
            if (length > 64) addError(errors, 'name', 'Must be at most 64 characters.');
        }
        return errors;
    },
};

export interface AppSecretAnswer {
    app: AppDto;
    clientSecret: string;
}

export const AppSecretAnswer = {
    empty: (): AppSecretAnswer => ({
        app: AppDto.empty(),
        clientSecret: '',
    }),
};

export interface CurrentProfile {
    id: string;
    name: string;
    email: string;
    avatarUrl?: string | null;
    admin: boolean;
    setupComplete: boolean;
    hasPassword: boolean;
}

export const CurrentProfile = {
    empty: (): CurrentProfile => ({
        id: '',
        name: '',
        email: '',
        avatarUrl: null,
        admin: false,
        setupComplete: false,
        hasPassword: false,
    }),
    bounds: {
        name: { autocomplete: 'name' },
        email: { autocomplete: 'email', type: 'email' },
    },
};

export interface GrantDto {
    appId: string;
    permissions: Permissions[];
}

export const GrantDto = {
    empty: (): GrantDto => ({
        appId: '',
        permissions: [],
    }),
};

export interface GrantRequest {
    access: boolean;
    permissions?: Permissions[];
}

export const GrantRequest = {
    empty: (): GrantRequest => ({
        access: false,
        permissions: [],
    }),
};

export interface GroupDto {
    id: string;
    name: string;
    members: string[];
}

export const GroupDto = {
    empty: (): GroupDto => ({
        id: '',
        name: '',
        members: [],
    }),
    bounds: {
        name: { autocomplete: 'name' },
    },
};

export interface GroupRequest {
    name: string;
    members?: string[];
}

export const GroupRequest = {
    empty: (): GroupRequest => ({
        name: '',
        members: [],
    }),
    bounds: {
        name: { required: true, minlength: 1, maxlength: 64, autocomplete: 'name' },
    },
    validate: (value: GroupRequest): Record<string, string[]> => {
        const errors: Record<string, string[]> = {};
        if (typeof value.name === 'string') {
            const length = [...value.name].length;
            if (length < 1) addError(errors, 'name', 'Must be at least 1 character.');
            if (length > 64) addError(errors, 'name', 'Must be at most 64 characters.');
        }
        return errors;
    },
};

export interface ImageUpload {
    data: string;
}

export const ImageUpload = {
    empty: (): ImageUpload => ({
        data: '',
    }),
};

export interface IssuedPasswordAnswer {
    user: UserSummary;
    password: string;
}

export const IssuedPasswordAnswer = {
    empty: (): IssuedPasswordAnswer => ({
        user: UserSummary.empty(),
        password: '',
    }),
    bounds: {
        password: { autocomplete: 'current-password', type: 'password' },
    },
};

export type JsonElement = Record<string, unknown>;

export interface LauncherApp {
    id: string;
    name: string;
    imageUrl?: string | null;
    launchUrl: string;
}

export const LauncherApp = {
    empty: (): LauncherApp => ({
        id: '',
        name: '',
        imageUrl: null,
        launchUrl: '',
    }),
    bounds: {
        name: { autocomplete: 'name' },
    },
};

export interface NameChange {
    name: string;
}

export const NameChange = {
    empty: (): NameChange => ({
        name: '',
    }),
    bounds: {
        name: { required: true, minlength: 3, maxlength: 64, autocomplete: 'name' },
    },
    validate: (value: NameChange): Record<string, string[]> => {
        const errors: Record<string, string[]> = {};
        if (typeof value.name === 'string') {
            const length = [...value.name].length;
            if (length < 3) addError(errors, 'name', 'Must be at least 3 characters.');
            if (length > 64) addError(errors, 'name', 'Must be at most 64 characters.');
        }
        return errors;
    },
};

export interface OidcInfo {
    issuer: string;
    discoveryUrl: string;
}

export const OidcInfo = {
    empty: (): OidcInfo => ({
        issuer: '',
        discoveryUrl: '',
    }),
};

export interface OwnerRequest {
    name: string;
    email: string;
    password: string;
}

export const OwnerRequest = {
    empty: (): OwnerRequest => ({
        name: '',
        email: '',
        password: '',
    }),
    bounds: {
        name: { required: true, minlength: 3, maxlength: 64, autocomplete: 'name' },
        email: { autocomplete: 'email', type: 'email' },
        password: { autocomplete: 'new-password', type: 'password' },
    },
    validate: (value: OwnerRequest): Record<string, string[]> => {
        const errors: Record<string, string[]> = {};
        if (typeof value.name === 'string') {
            const length = [...value.name].length;
            if (length < 3) addError(errors, 'name', 'Must be at least 3 characters.');
            if (length > 64) addError(errors, 'name', 'Must be at most 64 characters.');
        }
        if (typeof value.email === 'string') {
            if (!(matches('^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$', value.email))) addError(errors, 'email', 'Must be an email address, such as name@example.com.');
        }
        if (typeof value.password === 'string') {
            if (!(matches('^[\\s\\S]{10,}$', value.password) && matches('[a-z]', value.password) && matches('[A-Z]', value.password) && matches('[0-9]', value.password))) addError(errors, 'password', 'Must have at least 10 characters, a lowercase letter, an uppercase letter and a digit.');
        }
        return errors;
    },
};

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

export interface PasskeyInfo {
    credentialId: string;
    createdAt: IsoDateTime;
}

export const PasskeyInfo = {
    empty: (): PasskeyInfo => ({
        credentialId: '',
        createdAt: '' as IsoDateTime,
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

export interface PasswordChange {
    currentPassword: string;
    newPassword: string;
}

export const PasswordChange = {
    empty: (): PasswordChange => ({
        currentPassword: '',
        newPassword: '',
    }),
    bounds: {
        currentPassword: { autocomplete: 'current-password', type: 'password' },
        newPassword: { autocomplete: 'new-password', type: 'password' },
    },
    validate: (value: PasswordChange): Record<string, string[]> => {
        const errors: Record<string, string[]> = {};
        if (typeof value.newPassword === 'string') {
            if (!(matches('^[\\s\\S]{10,}$', value.newPassword) && matches('[a-z]', value.newPassword) && matches('[A-Z]', value.newPassword) && matches('[0-9]', value.newPassword))) addError(errors, 'newPassword', 'Must have at least 10 characters, a lowercase letter, an uppercase letter and a digit.');
        }
        return errors;
    },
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

export const Permissions = {
    USER: 'USER',
    ADMIN: 'ADMIN',
} as const;

export type Permissions = (typeof Permissions)[keyof typeof Permissions];

export const PermissionsLength = { min: 4, max: 5 } as const;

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

export interface SignInMethodsAnswer {
    password: boolean;
    passkey: boolean;
}

export const SignInMethodsAnswer = {
    empty: (): SignInMethodsAnswer => ({
        password: false,
        passkey: false,
    }),
};

export interface UserRequest {
    name: string;
    email: string;
    admin: boolean;
}

export const UserRequest = {
    empty: (): UserRequest => ({
        name: '',
        email: '',
        admin: false,
    }),
    bounds: {
        name: { required: true, minlength: 3, maxlength: 64, autocomplete: 'name' },
        email: { autocomplete: 'email', type: 'email' },
    },
    validate: (value: UserRequest): Record<string, string[]> => {
        const errors: Record<string, string[]> = {};
        if (typeof value.name === 'string') {
            const length = [...value.name].length;
            if (length < 3) addError(errors, 'name', 'Must be at least 3 characters.');
            if (length > 64) addError(errors, 'name', 'Must be at most 64 characters.');
        }
        if (typeof value.email === 'string') {
            if (!(matches('^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$', value.email))) addError(errors, 'email', 'Must be an email address, such as name@example.com.');
        }
        return errors;
    },
};

export interface UserSummary {
    id: string;
    name: string;
    email: string;
    avatarUrl?: string | null;
    admin: boolean;
    setupComplete: boolean;
    passkeys: number;
}

export const UserSummary = {
    empty: (): UserSummary => ({
        id: '',
        name: '',
        email: '',
        avatarUrl: null,
        admin: false,
        setupComplete: false,
        passkeys: 0,
    }),
    bounds: {
        name: { autocomplete: 'name' },
        email: { autocomplete: 'email', type: 'email' },
        passkeys: { required: true },
    },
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
