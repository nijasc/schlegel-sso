<script lang="ts">
    import { api, currentUser, ApiError, type ProfilePreview } from '#api';
    import Icon from '#icon';
    import Avatar from '#lib/components/common/Avatar.svelte';
    import { routes } from '#routes';
    import { onMount } from 'svelte';
    import { goto } from '$app/navigation';
    import { browserSupportsWebAuthn, loginWithPasskey, registerPasskey } from '#lib/passkey.ts';
    import { toast } from '#lib/ktor-svelte/toasts.ts';

    interface Props {
        profile: ProfilePreview;
        callback: string | null;
    }

    type Step = 'loading' | 'passkey' | 'password' | 'setup-passkey';

    let { profile, callback }: Props = $props();

    let step = $state<Step>('loading');
    let error = $state<string | null>(null);
    let busy = $state(false);
    let password = $state('');

    onMount(async () => {
        const { method } = await api.profiles.getAuthMethod(profile.id);
        if (method === 'PASSKEY') {
            step = 'passkey';
            await signInWithPasskey();
        } else {
            step = 'password';
        }
    });

    function messageOf(e: unknown, fallback: string): string {
        if (e instanceof ApiError && e.status === 429) return 'Too many attempts. Please wait a minute.';
        if (e instanceof ApiError && typeof (e.body as { message?: unknown })?.message === 'string') {
            return (e.body as { message: string }).message;
        }
        if (e instanceof DOMException && e.name === 'NotAllowedError') return 'The passkey prompt was cancelled.';
        return fallback;
    }

    function finish() {
        void goto(routes.profile());
    }

    async function signInWithPasskey() {
        error = null;
        busy = true;
        try {
            currentUser.set(await loginWithPasskey(profile.id));
            finish();
        } catch (e) {
            error = messageOf(e, 'Authentication failed');
        } finally {
            busy = false;
        }
    }

    async function signInWithPassword(event: SubmitEvent) {
        event.preventDefault();
        error = null;
        busy = true;
        try {
            currentUser.set(await api.profiles.authPassword(profile.id, { password }, { silent: true }));
            password = '';
            if (browserSupportsWebAuthn()) step = 'setup-passkey';
            else finish();
        } catch (e) {
            error = messageOf(e, 'Sign in failed');
        } finally {
            busy = false;
        }
    }

    async function setUpPasskey() {
        error = null;
        busy = true;
        try {
            await registerPasskey();
            toast('Passkey set up. From now on you sign in with your passkey.', { kind: 'success' });
            finish();
        } catch (e) {
            error = messageOf(e, 'The passkey could not be set up');
        } finally {
            busy = false;
        }
    }
</script>

<div class="flex shadow flex-row space-x-4 p-4 bg-base-200 text-center text-lg rounded-box md:w-fit w-full">
    <Avatar profile={profile} />
    <div class="flex flex-col space-y-2 w-64">
        {#if step === 'setup-passkey'}
            <span class="text-2xl">Set up a passkey?</span>
            <span class="text-sm text-base-content/60">
                Sign in faster and safer with your device. Once set up, {profile.name} signs in with the passkey only.
            </span>
            {#if error}
                <span class="text-sm text-error">{error}</span>
            {/if}
            <button onclick={setUpPasskey} class="btn btn-primary w-full" disabled={busy}>
                <Icon name="UserKey" />
                Set up passkey
            </button>
            <button onclick={finish} class="btn btn-ghost w-full" disabled={busy}>Not now</button>
        {:else}
            <span class="text-2xl">Sign in as {profile.name}</span>
            {#if step === 'loading'}
                <span class="loading loading-spinner self-center"></span>
            {:else if step === 'password'}
                <form onsubmit={signInWithPassword} class="flex flex-col space-y-2">
                    <input
                        type="password"
                        class="input w-full"
                        class:input-error={error}
                        placeholder="Password"
                        autocomplete="current-password"
                        bind:value={password}
                        required
                        disabled={busy}
                    />
                    {#if error}
                        <span class="text-sm text-error">{error}</span>
                    {/if}
                    <button type="submit" class="btn btn-primary w-full" disabled={busy || password.length === 0}>
                        <Icon name="LogIn" />
                        Sign in
                    </button>
                </form>
            {:else if error}
                <div class="bg-error/40 shadow p-4 flex flex-col items-center text-base-content/60 rounded-box">
                    <span>{error}</span>
                    <button onclick={signInWithPasskey} class="btn btn-error w-full" disabled={busy}>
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
        {/if}
    </div>
</div>
{#if step !== 'setup-passkey'}
    <a
        class="underline text-sm flex flex-row text-base-content/60 items-center hover:space-x-1 hover:text-base-content/80 transition-all duration-300"
        href={routes.home({ query: { callback: callback ?? undefined } })}
    >
        <span>Switch account</span>
        <Icon name="ChevronRight" size={16} />
    </a>
{/if}
