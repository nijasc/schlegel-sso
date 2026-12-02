import type { PageLoad } from './$types';
import {defineQuery, readQuery, routes} from '#routes';

export const prerender = false;
export const _query = defineQuery({
    first: 'boolean'
});

export const load: PageLoad = async (event) => {
    const query = readQuery(event.url, _query);

    let first = query.first

    return {
        first
    }
}
