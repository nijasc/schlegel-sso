<script lang="ts">
    import type {PageProps} from './$types';
    import SelectProfile from '#lib/components/home/SelectProfile.svelte';
    import ProfileSignIn from '#lib/components/home/ProfileSignIn.svelte';

    let { data }: PageProps = $props();
</script>

<main class="flex justify-center space-y-4 flex-col items-center w-screen min-h-screen select-none">
    {#if !data.profile}
        <SelectProfile profiles={data.profiles} callback={data.callback} />
    {:else}
        <ProfileSignIn profile={data.profile} callback={data.callback} />
    {/if}
</main>
