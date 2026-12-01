<script lang="ts">
    import type { ProfilePreview } from '#api';
    import Icon from '#icon';
    import Avatar from '#lib/components/common/Avatar.svelte';
    import { routes } from '#routes';
    import { onMount } from 'svelte';
    import { loginWithPasskey } from '#lib/passkey.ts';
    import { toast } from '#lib/ktor-svelte/toasts.ts';

    interface Props {
        profile: ProfilePreview;
        callback: string | null;
    }

    let { profile, callback }: Props = $props();

    let error = $state(false);

    onMount(() => {
        signIn();
    });

    async function signIn() {
        error = false;
        await loginWithPasskey(profile.id).catch((e) => {
            error = true;
        });
    }
</script>

<div class="flex shadow flex-row space-x-4 p-4 bg-base-200 text-center text-lg rounded-box md:w-fit w-full">
    <Avatar url={profile.avatarUrl} name={profile.name} />
    <div class="flex flex-col space-y-2 w-64">
        <span class="text-2xl">Sign in as {profile.name}</span>
        {#if error}
            <div class="bg-error/40 shadow p-4 flex flex-col items-center text-base-content/60 rounded-box">
                <span>Authentication failed</span>
                <button onclick={signIn} class="btn btn-error w-full">
                    <Icon name="RefreshCw" />
                    Try again
                </button>
            </div>
        {:else}
            <span class="bg-base-300 shadow p-4 flex flex-col items-center text-base-content/60 rounded-box">
                <Icon name="UserKey" />
                <span>Secure passkey login</span>
            </span>
        {/if}
    </div>
</div>
<a
    class="underline text-sm flex flex-row text-base-content/60 items-center hover:space-x-1 hover:text-base-content/80 transition-all duration-300"
    href={routes.home({ query: { callback: callback } })}
>
    <span>Switch account</span>
    <Icon name="ChevronRight" size={16} />
</a>
