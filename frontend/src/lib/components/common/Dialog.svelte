<script lang="ts">
    import type { Snippet } from 'svelte';

    interface Props {
        open: boolean;
        title: string;
        children: Snippet;
        actions?: Snippet;
    }

    let { open = $bindable(), title, children, actions }: Props = $props();

    let dialog: HTMLDialogElement;

    $effect(() => {
        if (open && !dialog.open) dialog.showModal();
        if (!open && dialog.open) dialog.close();
    });
</script>

<dialog bind:this={dialog} class="modal" onclose={() => (open = false)}>
    <div class="modal-box flex flex-col space-y-4">
        <h3 class="text-xl">{title}</h3>
        {@render children()}
        {#if actions}
            <div class="modal-action mt-0">
                {@render actions()}
            </div>
        {/if}
    </div>
    <form method="dialog" class="modal-backdrop">
        <button aria-label="Close">close</button>
    </form>
</dialog>
