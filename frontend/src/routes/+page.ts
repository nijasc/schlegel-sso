import type { PageLoad } from './$types';
import { apiWith, type ProfilePreview } from '#api';
import { defineQuery, readQuery, routes } from '#routes';
import { redirect } from '@sveltejs/kit';

export const prerender = false;

export const _query = defineQuery({
    profile: 'string',
    next: 'string'
});

export const load: PageLoad = async (event) => {
    const profileApi = apiWith(event).profiles;
    const profiles = await profileApi.list();

    if (profiles.length == 0) redirect(307, routes.welcome());

    const query = readQuery(event.url, _query);
    const profile: ProfilePreview | null = profiles.find((it) => it.id === query.profile) ?? null;

    return {
        profiles,
        profile,
        next: query.next ?? null
    };
};
