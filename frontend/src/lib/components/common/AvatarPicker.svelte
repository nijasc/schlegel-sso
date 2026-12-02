<script lang="ts">
    import { api, currentUser, type CurrentProfile } from '#api';
    import Icon from '#icon';
    import Avatar from '#lib/components/common/Avatar.svelte';

    interface Props {
        user: CurrentProfile;
    }

    let { user }: Props = $props();

    const SIZE = 256;

    let input: HTMLInputElement;
    let busy = $state(false);

    async function resize(file: File): Promise<string> {
        const bitmap = await createImageBitmap(file);
        const side = Math.min(bitmap.width, bitmap.height);
        const canvas = document.createElement('canvas');
        canvas.width = SIZE;
        canvas.height = SIZE;
        canvas
            .getContext('2d')!
            .drawImage(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side, 0, 0, SIZE, SIZE);
        bitmap.close();
        return canvas.toDataURL('image/webp', 0.85);
    }

    async function pick() {
        const file = input.files?.[0];
        if (!file) return;
        busy = true;
        try {
            currentUser.set(await api.me.putAvatar({ data: await resize(file) }));
        } finally {
            busy = false;
            input.value = '';
        }
    }

    async function remove() {
        busy = true;
        try {
            currentUser.set(await api.me.deleteAvatar());
        } finally {
            busy = false;
        }
    }
</script>

<div class="flex flex-col items-center space-y-2">
    <button
        type="button"
        class="group relative cursor-pointer rounded-box"
        onclick={() => input.click()}
        disabled={busy}
        aria-label="Change avatar"
    >
        <Avatar url={user.avatarUrl} name={user.name} size="large" morph={user.id} />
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
    {#if user.avatarUrl}
        <button
            type="button"
            class="text-sm text-base-content/60 underline hover:text-base-content/80"
            onclick={remove}
            disabled={busy}
        >
            Remove avatar
        </button>
    {/if}
    <input bind:this={input} type="file" accept="image/png,image/jpeg,image/webp" class="hidden" onchange={pick} />
</div>
