<script lang="ts">
    import '#lib/ktor-svelte/app.css';
    import ThemeToggle from '#components/ThemeToggle.svelte';
    import { onNavigate } from '$app/navigation';

    let { children } = $props();

    onNavigate((navigation) => {
        if (!document.startViewTransition) return;
        return new Promise((resolve) => {
            document.startViewTransition(async () => {
                resolve();
                await navigation.complete;
            });
        });
    });
</script>

{@render children()}
<div class="fixed bottom-4 left-4">
    <ThemeToggle />
</div>

<style>
    :global(::view-transition-old(root)),
    :global(::view-transition-new(root)) {
        animation-duration: 250ms;
    }

    :global(::view-transition-group(*)) {
        animation-duration: 350ms;
        animation-timing-function: cubic-bezier(0.2, 0, 0, 1);
    }

    @media (prefers-reduced-motion: reduce) {
        :global(::view-transition-group(*)),
        :global(::view-transition-old(*)),
        :global(::view-transition-new(*)) {
            animation: none !important;
        }
    }
</style>
