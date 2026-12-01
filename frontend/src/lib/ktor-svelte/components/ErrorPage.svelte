<script lang="ts">
    import { page } from '$app/state';

    interface Props {
        home?: string;
    }

    let { home = '/' }: Props = $props();

    const status = $derived(page.error?.status ?? page.status);
    const given = $derived(page.error?.message ?? '');
    const fallback = $derived(status === 404 ? 'This page does not exist.' : status === 403 ? 'You are not allowed to see this page.' : status === 401 ? 'Sign in to see this page.' : 'Something went wrong. Please try again.');
    const standard = ['', 'Not Found', 'Internal Error', 'Forbidden', 'Unauthorized'];
    const message = $derived(standard.includes(given) ? fallback : given);
    const requestId = $derived(status >= 500 ? page.error?.requestId : undefined);
</script>

<svelte:head>
    <title>{status}</title>
</svelte:head>

<div class="grid justify-items-center gap-4 py-16 text-center">
    <h1 class="text-6xl font-bold">{status}</h1>
    <p id="error-message" class="text-lg">{message}</p>
    {#if requestId}<p id="error-request-id" class="text-sm opacity-70">Request ID: <code>{requestId}</code></p>{/if}
    <a class="btn btn-primary" href={home}>Back to the start page</a>
</div>
