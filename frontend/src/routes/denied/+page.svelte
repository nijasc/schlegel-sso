<script lang="ts">
    import { routes } from '#routes';
    import { page } from '$app/state';
    import Icon from '#icon';
    import AppIcon from '#lib/components/common/AppIcon.svelte';

    let app = $derived(page.url.searchParams.get('app'));
    let reason = $derived(page.url.searchParams.get('reason'));
    let image = $derived(
        page.url.searchParams.get('image')?.startsWith('/api/apps/') ? page.url.searchParams.get('image') : null
    );
</script>

<main class="flex min-h-screen w-full items-center justify-center p-4">
    <div class="flex w-full max-w-sm flex-col items-center space-y-3 rounded-box bg-base-200 p-4 text-center shadow">
        {#if app}
            <AppIcon url={image} name={app} size="large" />
        {:else}
            <Icon name="ShieldX" size={40} />
        {/if}
        <span class="text-2xl">No access</span>
        <span class="text-sm text-base-content/60">
            {#if app}
                You are not allowed to use {app}. Ask an administrator to add you to a group with access.
            {:else}
                {reason ?? 'This sign-in request is not valid.'}
            {/if}
        </span>
        <a href={routes.profile()} class="btn btn-primary w-full">
            <Icon name="ArrowLeft" size={16} />
            Back to your profile
        </a>
    </div>
</main>
