<script lang="ts">
    import type {PageProps} from './$types';
    import CreateOwnerProfileWizard from "#lib/components/profile/CreateOwnerProfileWizard.svelte";
    import CreateProfile from "#lib/components/profile/CreateProfile.svelte";

    let {data}: PageProps = $props()
</script>

<main class="w-full flex justify-center items-center h-screen">
    <div class="bg-base-200 p-4 rounded-box shadow">
        {#if data.first}
            <CreateOwnerProfileWizard />
        {:else}
            <CreateProfile />
        {/if}
    </div>
</main>
