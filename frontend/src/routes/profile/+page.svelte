<script lang="ts">
    import { api, currentUser } from '#api';
    import Icon from '#icon';
    import Avatar from '#lib/components/common/Avatar.svelte';
    import { routes } from '#routes';
    import { goto } from '$app/navigation';
    import { onMount } from 'svelte';

    onMount(async () => {
        if (!(await currentUser.load())) await goto(routes.home());
    });

    async function signOut() {
        await api.session.delete();
        currentUser.clear();
        await goto(routes.home());
    }
</script>

<main class="flex justify-center space-y-4 flex-col items-center w-screen min-h-screen select-none">
    {#if currentUser.user}
        <div class="flex shadow flex-row space-x-4 p-4 bg-base-200 text-lg rounded-box md:w-fit w-full">
            <Avatar url={currentUser.user.avatarUrl} name={currentUser.user.name} />
            <div class="flex flex-col space-y-2 w-64">
                <span class="text-2xl">{currentUser.user.name}</span>
                <span class="text-sm text-base-content/60">{currentUser.user.email}</span>
                <button onclick={signOut} class="btn btn-ghost w-full">
                    <Icon name="LogOut" />
                    Sign out
                </button>
            </div>
        </div>
    {:else}
        <span class="loading loading-spinner"></span>
    {/if}
</main>
