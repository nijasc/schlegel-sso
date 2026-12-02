<script lang="ts">
    import type { PageProps } from './$types';
    import SelectProfile from '#lib/components/home/SelectProfile.svelte';
    import ProfileSignIn from '#lib/components/home/ProfileSignIn.svelte';

    let { data }: PageProps = $props();
</script>

<main class="flex min-h-screen w-screen select-none flex-col items-center justify-center space-y-4">
    {#if !data.profile}
        <SelectProfile profiles={data.profiles} next={data.next} />
    {:else}
        {#key data.profile.id}
            <ProfileSignIn profile={data.profile} next={data.next} />
        {/key}
    {/if}
</main>
