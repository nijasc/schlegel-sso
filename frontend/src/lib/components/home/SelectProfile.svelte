<script lang="ts">
    import type { ProfilePreview } from '#api';
    import { routes } from '#routes';
    import Icon from '#icon';
    import Avatar from '#lib/components/common/Avatar.svelte';

    interface Props {
        profiles: ProfilePreview[];
        callback: string | null;
    }

    let { profiles, callback = null }: Props = $props();
</script>

<span class="text-xl">Select a profile</span>
<div class="grid grid-cols-1 md:grid-cols-4 gap-4 w-full px-8 md:w-fit">
    {#each profiles as profile}
        <a
            href={routes.home({ query: { profile: profile.id, callback: callback } })}
            class="flex border border-base-300 flex-row md:flex-col space-x-4 hover:scale-110 transition-all duration-300 md:space-x-0 md:space-y-3 p-4 shadow bg-base-200 text-center text-lg rounded-box md:w-fit w-full"
        >
            <Avatar url={profile.avatarUrl} name={profile.name} />
            <span>{profile.name}</span>
        </a>
    {/each}
</div>
