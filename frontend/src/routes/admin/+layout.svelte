<script lang="ts">
    import { routes } from '#routes';
    import { goto } from '$app/navigation';
    import { page } from '$app/state';
    import { currentUser } from '#api';
    import Icon from '#icon';
    import Avatar from '#lib/components/common/Avatar.svelte';
    import { requireUser } from '#lib/session.ts';
    import { onMount } from 'svelte';

    let { children } = $props();

    let ready = $state(false);
    let user = $derived(currentUser.user);

    const tabs = [
        { href: routes.admin(), label: 'Users', icon: 'Users' },
        { href: routes.adminGroups(), label: 'Groups', icon: 'Boxes' },
        { href: routes.adminApps(), label: 'Apps', icon: 'AppWindow' }
    ] as const;

    onMount(async () => {
        const loaded = await requireUser();
        if (!loaded) return;
        if (!loaded.admin) return goto(routes.profile());
        ready = true;
    });
</script>

<main class="flex min-h-screen w-full justify-center p-4">
    {#if ready && user}
        <div class="flex w-full max-w-3xl flex-col space-y-4 py-4">
            <header class="flex flex-row items-center justify-between">
                <a
                    href={routes.profile()}
                    class="flex flex-row items-center space-x-3 text-base-content/80 hover:text-base-content"
                >
                    <Avatar url={user.avatarUrl} name={user.name} size="small" morph={user.id} />
                    <span class="text-lg">{user.name}</span>
                </a>
                <span class="flex flex-row items-center space-x-1 text-base-content/60">
                    <Icon name="Shield" size={16} />
                    <span>Admin</span>
                </span>
            </header>
            <nav class="tabs tabs-box w-full bg-base-200 shadow">
                {#each tabs as tab (tab.href)}
                    <a href={tab.href} class="tab flex-1 space-x-2" class:tab-active={page.url.pathname === tab.href}>
                        <Icon name={tab.icon} size={16} />
                        <span>{tab.label}</span>
                    </a>
                {/each}
            </nav>
            {@render children()}
        </div>
    {:else}
        <span class="loading loading-spinner self-center"></span>
    {/if}
</main>
