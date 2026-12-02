<script lang="ts">
    import { routes } from '#routes';
    import { page } from '$app/state';
    import Icon from '#icon';

    let app = $derived(page.url.searchParams.get('app'));
    let reason = $derived(page.url.searchParams.get('reason'));
</script>

<main class="flex min-h-screen w-full items-center justify-center p-4">
    <div class="flex w-full max-w-sm flex-col items-center space-y-3 rounded-box bg-base-200 p-4 text-center shadow">
        <Icon name="ShieldX" size={40} />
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
