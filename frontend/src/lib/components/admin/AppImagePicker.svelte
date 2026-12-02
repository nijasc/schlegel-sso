<script lang="ts">
    import { api, type AppDto } from '#api';
    import Icon from '#icon';
    import AppIcon from '#lib/components/common/AppIcon.svelte';
    import { IMAGE_TYPES, resizeImage } from '#lib/images.ts';

    interface Props {
        app: AppDto;
        onchange: (app: AppDto) => void;
    }

    let { app, onchange }: Props = $props();

    let input: HTMLInputElement;
    let busy = $state(false);

    async function pick() {
        const file = input.files?.[0];
        if (!file) return;
        busy = true;
        try {
            onchange(await api.admin.putAppsImage(app.id, { data: await resizeImage(file) }));
        } finally {
            busy = false;
            input.value = '';
        }
    }

    async function remove() {
        busy = true;
        try {
            onchange(await api.admin.deleteAppsImage(app.id));
        } finally {
            busy = false;
        }
    }
</script>

<div class="flex flex-row items-center space-x-3">
    <button
        type="button"
        class="group relative cursor-pointer rounded-box"
        onclick={() => input.click()}
        disabled={busy}
        aria-label="Change image of {app.name}"
    >
        <AppIcon url={app.imageUrl} name={app.name} size="large" />
        <span
            class="absolute inset-0 flex items-center justify-center rounded-box bg-base-content/40 text-base-100 opacity-0 transition-opacity duration-300 group-hover:opacity-100"
            class:opacity-100={busy}
        >
            {#if busy}
                <span class="loading loading-spinner"></span>
            {:else}
                <Icon name="Camera" />
            {/if}
        </span>
    </button>
    {#if app.imageUrl}
        <button
            type="button"
            class="text-sm text-base-content/60 underline hover:text-base-content/80"
            onclick={remove}
            disabled={busy}
        >
            Remove image
        </button>
    {/if}
    <input bind:this={input} type="file" accept={IMAGE_TYPES} class="hidden" onchange={pick} />
</div>
