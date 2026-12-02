<script lang="ts">
    import Icon from '#icon';

    type Size = 'small' | 'medium' | 'large';

    interface Props {
        url?: string | null;
        name: string;
        size?: Size;
    }

    const sizeClasses: Record<Size, string> = {
        small: 'size-8',
        medium: 'size-12',
        large: 'size-16 md:size-20'
    };

    const iconSizes: Record<Size, number> = { small: 16, medium: 20, large: 28 };

    let { url, name, size = 'small' }: Props = $props();
</script>

{#if url}
    <img class="icon {sizeClasses[size]} object-cover" src={url} alt={name} />
{:else}
    <div class="icon {sizeClasses[size]}" role="img" aria-label={name}>
        <span aria-hidden="true"><Icon name="AppWindow" size={iconSizes[size]} /></span>
    </div>
{/if}

<style lang="postcss">
    @reference "../../ktor-svelte/app.css";

    .icon {
        @apply flex shrink-0 items-center justify-center rounded-box border border-base-300 bg-base-300 shadow;
    }
</style>
