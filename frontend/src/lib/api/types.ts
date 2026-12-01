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
