<script lang="ts">
    import { routes } from '#routes';
    import { api, ApiError, type ProfilePreview, type SignInMethodsAnswer } from '#api';
    import Icon from '#icon';
    import Avatar from '#lib/components/common/Avatar.svelte';
    import { onMount } from 'svelte';
    import { fade } from 'svelte/transition';
    import { loginWithPasskey, passkeyError } from '#lib/passkey.ts';
    import { continueAs } from '#lib/session.ts';

    interface Props {
        profile: ProfilePreview;
        next: string | null;
    }

    let { profile, next }: Props = $props();

    let methods = $state<SignInMethodsAnswer | null>(null);
    let usePassword = $state(false);
    let error = $state<string | null>(null);
    let busy = $state(false);
    let password = $state('');

    let switchHref = $derived(routes.home({ query: { next: next ?? undefined } }));

    onMount(async () => {
        methods = await api.profiles.getAuthMethod(profile.id);
        usePassword = !methods.passkey;
        if (methods.passkey) await signInWithPasskey();
    });

    function messageOf(e: unknown, fallback: string): string {
        if (e instanceof ApiError && e.status === 429) return 'Too many attempts. Please wait a minute.';
        return passkeyError(e, fallback);
    }

    async function signInWithPasskey() {
        error = null;
        busy = true;
        try {
            await continueAs(await loginWithPasskey(profile.id));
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
            await continueAs(await api.profiles.authPassword(profile.id, { password }, { silent: true }));
        } catch (e) {
            error = messageOf(e, 'Sign in failed');
        } finally {
            busy = false;
        }
    }
</script>

<div class="flex w-full flex-row space-x-4 rounded-box bg-base-200 p-4 text-center text-lg shadow md:w-fit">
    <Avatar url={profile.avatarUrl} name={profile.name} admin={profile.admin} morph={profile.id} />
    <div class="flex w-64 flex-col space-y-2">
        <span class="text-2xl">
            Sign in as <span style:view-transition-name="name-{profile.id}">{profile.name}</span>
        </span>
        {#if !methods}
            <span class="loading loading-spinner self-center"></span>
        {:else if usePassword}
            <form in:fade={{ duration: 200 }} onsubmit={signInWithPassword} class="flex flex-col space-y-2">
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
                {#if methods.passkey}
                    <button
                        type="button"
                        class="text-sm text-base-content/60 underline"
                        onclick={() => (usePassword = false)}
                    >
                        Use passkey instead
                    </button>
                {/if}
            </form>
        {:else if error}
            <div
                in:fade={{ duration: 200 }}
                class="flex flex-col items-center rounded-box bg-error/40 p-4 text-base-content/60 shadow"
            >
                <span>{error}</span>
                <button onclick={signInWithPasskey} class="btn btn-error w-full" disabled={busy}>
                    <Icon name="RefreshCw" />
                    Try again
                </button>
            </div>
        {:else}
            <span
                in:fade={{ duration: 200 }}
                class="flex flex-col items-center rounded-box bg-base-300 p-4 text-base-content/60 shadow"
            >
                <Icon name="UserKey" />
                <span>Secure passkey login</span>
            </span>
        {/if}
        {#if methods?.passkey && methods.password && !usePassword}
            <button type="button" class="text-sm text-base-content/60 underline" onclick={() => (usePassword = true)}>
                Use password instead
            </button>
        {/if}
    </div>
</div>
<a
    class="flex flex-row items-center text-sm text-base-content/60 underline transition-all duration-300 hover:space-x-1 hover:text-base-content/80"
    href={switchHref}
>
    <span>Switch account</span>
    <Icon name="ChevronRight" size={16} />
</a>
