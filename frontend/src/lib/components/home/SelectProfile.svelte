<script lang="ts">
    import { routes } from '#routes';
    import type { ProfilePreview } from '#api';
    import Avatar from '#lib/components/common/Avatar.svelte';

    interface Props {
        profiles: ProfilePreview[];
        next: string | null;
    }

    let { profiles, next }: Props = $props();

    function href(profile: ProfilePreview): string {
        return routes.home({ query: { profile: profile.id, next: next ?? undefined } });
    }
</script>

<span class="text-xl">Select a profile</span>
<div class="grid w-full grid-cols-1 gap-4 px-8 md:w-fit md:grid-cols-4">
    {#each profiles as profile (profile.id)}
        <a
            href={href(profile)}
            class="flex w-full flex-row space-x-4 rounded-box border border-base-300 bg-base-200 p-4 text-center text-lg shadow transition-all duration-300 hover:scale-110 md:w-fit md:flex-col md:space-x-0 md:space-y-3"
        >
            <Avatar url={profile.avatarUrl} name={profile.name} admin={profile.admin} morph={profile.id} />
            <span style:view-transition-name="name-{profile.id}">{profile.name}</span>
        </a>
    {/each}
</div>
