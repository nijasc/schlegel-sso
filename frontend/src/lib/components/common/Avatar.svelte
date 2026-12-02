<script lang="ts">
    import Icon from '#icon';

    type Size = 'small' | 'medium' | 'large';

    interface Props {
        url?: string | null;
        name?: string | null;
        admin?: boolean;
        size?: Size;
        morph?: string | null;
    }

    const sizeClasses: Record<Size, string> = {
        small: 'size-8 md:size-10',
        medium: 'size-16 md:size-32',
        large: 'size-24 md:size-40'
    };

    const iconSizes: Record<Size, number> = { small: 16, medium: 24, large: 32 };

    let { url, name, admin = false, size = 'medium', morph = null }: Props = $props();

    let avatarUrl = $derived(url?.trim());
    let avatarLabel = $derived(name?.trim() || 'User avatar');
</script>

<div class="relative size-fit" style:view-transition-name={morph ? `avatar-${morph}` : null}>
    {#if avatarUrl}
        <img class="avatar {sizeClasses[size]} object-cover" src={avatarUrl} alt={avatarLabel} />
    {:else}
        <div class="avatar {sizeClasses[size]}" role="img" aria-label={avatarLabel}>
            <span aria-hidden="true">
                <Icon name="User" size={iconSizes[size]} />
            </span>
        </div>
    {/if}

    {#if admin}
        <span class="absolute -right-2 -top-2 rotate-25 text-yellow-400">
            <span class="sr-only">Administrator</span>
            <span aria-hidden="true">
                <Icon name="Crown" />
            </span>
        </span>
    {/if}
</div>

<style lang="postcss">
    @reference "../../ktor-svelte/app.css";

    .avatar {
        @apply flex items-center justify-center rounded-box border border-base-300 bg-base-300 shadow;
    }
</style>
