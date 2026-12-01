<script lang="ts">
    import Icon from '#icon';

    interface Props {
        url: string | null;
        name: string;
        size: 'small' | 'medium' | 'large';
    }

    let { url, name, size = 'medium' }: Props = $props();
</script>

{#if url}
    <img class="avatar avatar-{size} object-cover" alt={name + ' Avatar'} src={url} />
{:else}
    <div class="avatar avatar-{size}">
        <Icon name="User" size={24} />
    </div>
{/if}

<style lang="postcss">
    @reference "../../ktor-svelte/app.css";

    .avatar {
        @apply rounded-box border border-base-300 bg-base-300 flex justify-center items-center shadow;
    }

    .avatar-small {
        @apply md:w-32 md:h-32 h-16 w-16;
    }

    .avatar-medium {
        @apply md:w-32 md:h-32 h-16 w-16;
    }

    .avatar-large {
        @apply md:w-32 md:h-32 h-16 w-16;
    }
</style>
