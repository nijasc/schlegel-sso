import type { PageLoad } from './$types';
import { apiWith, type ProfilePreview } from '#api';
import { defineQuery, readQuery } from '#routes';

export const prerender = false;

export const _query = defineQuery({
    profile: 'string',
    callback: 'string'
});

export const load: PageLoad = async (event) => {
    const profileApi = apiWith(event).profiles;
    const profiles = await profileApi.list();

    const query = readQuery(event.url, _query);
    let profile: ProfilePreview | null = null;

    if (query.profile) {
        profile = await profileApi.get(query.profile);
    }

    return {
        profiles,
        profile,
        callback: query.callback
    };
};
