<script lang="ts">
    import { routes } from '#routes';
    import { goto } from '$app/navigation';
    import { api, currentUser, type CurrentProfile } from '#api';
    import Icon from '#icon';
    import AvatarPicker from '#lib/components/common/AvatarPicker.svelte';
    import { browserSupportsWebAuthn, passkeyError, registerPasskey } from '#lib/passkey.ts';
    import { leave, nextTarget } from '#lib/session.ts';
    import { onMount } from 'svelte';
    import { fly } from 'svelte/transition';

    type Step = 'avatar' | 'name' | 'passkey';

    const steps: Step[] = ['avatar', 'name', 'passkey'];

    let step = $state<Step>('avatar');
    let direction = $state(1);
    let name = $state('');
    let busy = $state(false);
    let error = $state<string | null>(null);
    let hasPasskey = $state(false);

    let user = $derived(currentUser.user);

    onMount(async () => {
        const loaded = await currentUser.load();
        if (!loaded) return goto(routes.home());
        if (loaded.setupComplete) return leave(nextTarget());
        name = loaded.name;
        hasPasskey = (await api.me.getPasskeys()).length > 0;
    });

    function go(to: Step) {
        direction = steps.indexOf(to) > steps.indexOf(step) ? 1 : -1;
        error = null;
        step = to;
    }

    async function addPasskey() {
        error = null;
        busy = true;
        try {
            await registerPasskey();
            hasPasskey = true;
            await finish();
        } catch (e) {
            error = passkeyError(e, 'The passkey could not be set up.');
        } finally {
            busy = false;
        }
    }

    async function finish() {
        busy = true;
        try {
            const done: CurrentProfile = await api.me.setup({ name });
            currentUser.set(done);
            await leave(nextTarget());
        } finally {
            busy = false;
        }
    }
</script>

<main class="flex min-h-screen w-full items-center justify-center p-4">
    {#if user}
        <div class="flex w-full max-w-sm flex-col space-y-4 overflow-hidden rounded-box bg-base-200 p-4 shadow">
            <div class="flex flex-row justify-center space-x-2" aria-hidden="true">
                {#each steps as each (each)}
                    <span
                        class="h-1.5 rounded-full transition-all duration-300 {each === step
                            ? 'w-8 bg-primary'
                            : 'w-4 bg-base-300'}"
                    ></span>
                {/each}
            </div>
            {#key step}
                <div
                    class="flex flex-col items-center space-y-4 text-center"
                    in:fly={{ x: 40 * direction, duration: 250 }}
                >
                    {#if step === 'avatar'}
                        <span class="text-2xl">Pick an avatar</span>
                        <span class="text-sm text-base-content/60">So others recognise you at a glance.</span>
                        <AvatarPicker {user} />
                        <button class="btn btn-primary w-full" onclick={() => go('name')}>
                            {user.avatarUrl ? 'Continue' : 'Skip for now'}
                            <Icon name="ArrowRight" />
                        </button>
                    {:else if step === 'name'}
                        <span class="text-2xl">Your name</span>
                        <span class="text-sm text-base-content/60">This is how you appear in every app.</span>
                        <form
                            class="flex w-full flex-col space-y-2"
                            onsubmit={(event) => {
                                event.preventDefault();
                                go('passkey');
                            }}
                        >
                            <input
                                class="input w-full"
                                bind:value={name}
                                minlength="3"
                                maxlength="64"
                                required
                                autocomplete="name"
                            />
                            <div class="flex flex-row space-x-2">
                                <button type="button" class="btn btn-ghost" onclick={() => go('avatar')}>
                                    <Icon name="ArrowLeft" />
                                </button>
                                <button type="submit" class="btn btn-primary flex-1" disabled={name.trim().length < 3}>
                                    Continue
                                    <Icon name="ArrowRight" />
                                </button>
                            </div>
                        </form>
                    {:else}
                        <Icon name="FingerprintPattern" size={40} />
                        <span class="text-2xl">Create a passkey</span>
                        <span class="text-sm text-base-content/60">
                            {#if user.admin}
                                Sign in with your fingerprint, face or device PIN. As an administrator you can keep
                                using your password.
                            {:else}
                                From now on you sign in with your fingerprint, face or device PIN. Your password is
                                removed afterwards.
                            {/if}
                        </span>
                        {#if error}
                            <span class="text-sm text-error">{error}</span>
                        {/if}
                        {#if browserSupportsWebAuthn()}
                            <button class="btn btn-primary w-full" onclick={addPasskey} disabled={busy}>
                                <Icon name="UserKey" />
                                Create passkey
                            </button>
                        {:else}
                            <span class="text-sm text-error">This browser does not support passkeys.</span>
                        {/if}
                        <div class="flex w-full flex-row space-x-2">
                            <button class="btn btn-ghost" onclick={() => go('name')} disabled={busy}>
                                <Icon name="ArrowLeft" />
                            </button>
                            {#if user.admin || hasPasskey}
                                <button class="btn btn-ghost flex-1" onclick={finish} disabled={busy}>
                                    {hasPasskey ? 'Finish' : 'Skip for now'}
                                </button>
                            {/if}
                        </div>
                    {/if}
                </div>
            {/key}
        </div>
    {:else}
        <span class="loading loading-spinner"></span>
    {/if}
</main>
