<script lang="ts">
    import Icon from '#icon';
    import type { ProfilePreview } from '#api';
    import { icons } from '#lib/ktor-svelte/icons.ts';

    type Size = 'small' | 'medium' | 'large';

    interface Props {
        url?: string | null;
        name?: string | null;
        profile?: ProfilePreview | null;
        size?: Size;
    }

    const sizeClasses: Record<Size, string> = {
        small: 'size-8 md:size-10',
        medium: 'size-16 md:size-32',
        large: 'size-24 md:size-40',
    };

    let { url, name, profile, size = 'medium' }: Props = $props();

    const crown = icons.Crown!!;

    let avatarUrl = $derived(url?.trim() || profile?.avatarUrl?.trim());
    let avatarLabel = $derived(name?.trim() || profile?.name?.trim() || 'User avatar');
</script>

<div class="relative size-fit">
    {#if avatarUrl}
        <img
            class="avatar {sizeClasses[size]} object-cover"
            src={avatarUrl}
            alt={avatarLabel}
        />
    {:else}
        <div class="avatar {sizeClasses[size]}" role="img" aria-label={avatarLabel}>
            <span aria-hidden="true">
                <Icon name="User" size={24} />
            </span>
        </div>
    {/if}

    {#if profile?.admin && crown}
        <span class="absolute -right-2 -top-2 rotate-25 text-yellow-400">
            <span class="sr-only">Administrator</span>
            <span aria-hidden="true">
                <Icon name={crown.name} />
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
