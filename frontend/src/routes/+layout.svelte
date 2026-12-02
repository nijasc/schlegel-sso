<script lang="ts">
    import '#lib/ktor-svelte/app.css';
    import ThemeToggle from "#components/ThemeToggle.svelte";

    let { children } = $props();
</script>

{@render children()}
<div class="fixed bottom-4 left-4">
    <ThemeToggle />
</div>
