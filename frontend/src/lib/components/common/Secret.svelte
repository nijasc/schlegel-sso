<script lang="ts">
    import Icon from '#icon';
    import { copy } from '#lib/session.ts';

    interface Props {
        value: string;
        label?: string;
    }

    let { value, label }: Props = $props();

    let copied = $state(false);

    async function copyValue() {
        await copy(value);
        copied = true;
        setTimeout(() => (copied = false), 1500);
    }
</script>

<div class="flex flex-col space-y-1">
    {#if label}
        <span class="text-sm text-base-content/60">{label}</span>
    {/if}
    <div class="flex flex-row items-center space-x-2 rounded-box bg-base-300 p-2 shadow">
        <code class="flex-1 break-all text-sm">{value}</code>
        <button type="button" class="btn btn-ghost btn-sm btn-square" onclick={copyValue} aria-label="Copy">
            <Icon name={copied ? 'Check' : 'Copy'} size={16} />
        </button>
    </div>
</div>
