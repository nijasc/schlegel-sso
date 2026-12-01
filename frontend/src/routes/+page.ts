import type {PageLoad} from "./$types";
import {apiWith} from "#api";

export const prerender = false;

export const load: PageLoad = async (event) => {
    const profiles = await apiWith(event).profiles.list()
    const callback: string | null = event.url.searchParams.get("callback")
    const profileId: string | null = event.url.searchParams.get("profile")

    return {
        profiles,
        callback,
        profileId
    }
}
