<script lang="ts">
    import { routes } from '#routes';
    import { goto } from '$app/navigation';
    import { api, currentUser, PasswordChange, type LauncherApp, type PasskeyInfo } from '#api';
    import Field from '#components/Field.svelte';
    import PasswordStrength from '#components/PasswordStrength.svelte';
    import { formState } from '#lib/api/form-state.svelte.ts';
    import Icon from '#icon';
    import { confirmed } from '#lib/ktor-svelte/confirm.ts';
    import { toast } from '#lib/ktor-svelte/toasts.ts';
    import AvatarPicker from '#lib/components/common/AvatarPicker.svelte';
    import AppIcon from '#lib/components/common/AppIcon.svelte';
    import { passkeyError, registerPasskey } from '#lib/passkey.ts';
    import { requireUser } from '#lib/session.ts';
    import { onMount } from 'svelte';
    import { flip } from 'svelte/animate';
    import { fade, slide } from 'svelte/transition';

    let user = $derived(currentUser.user);
    let passkeys = $state<PasskeyInfo[]>([]);
    let apps = $state<LauncherApp[]>([]);
    let name = $state('');
    let editingName = $state(false);
    let busy = $state(false);
    const passwordForm = formState<PasswordChange>(PasswordChange.empty(), { validate: PasswordChange.validate });

    const dates = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' });

    onMount(async () => {
        const loaded = await requireUser();
        if (!loaded) return;
        name = loaded.name;
        [passkeys, apps] = await Promise.all([api.me.getPasskeys(), api.me.getApps()]);
    });

    async function saveName(event: SubmitEvent) {
        event.preventDefault();
        busy = true;
        try {
            currentUser.set(await api.me.putName({ name }));
            editingName = false;
        } finally {
            busy = false;
        }
    }

    async function addPasskey() {
        busy = true;
        try {
            const added = await registerPasskey();
            passkeys = [...passkeys, added];
            await currentUser.reload();
            toast('Passkey added.', { kind: 'success' });
        } catch (e) {
            toast(passkeyError(e, 'The passkey could not be added.'), { kind: 'error' });
        } finally {
            busy = false;
        }
    }

    function removePasskey(passkey: PasskeyInfo) {
        return confirmed(
            'Remove this passkey?',
            async () => {
                await api.me.deletePasskeys(passkey.credentialId);
                passkeys = passkeys.filter((it) => it.credentialId !== passkey.credentialId);
            },
            { danger: true, confirm: 'Remove' }
        );
    }

    async function changePassword(event: SubmitEvent) {
        event.preventDefault();
        const changed = await passwordForm.submit((draft) => api.me.putPassword(draft));
        if (!changed) return;
        currentUser.set(changed);
        passwordForm.reset(PasswordChange.empty());
        toast('Password changed.', { kind: 'success' });
    }

    async function signOut() {
        await api.session.delete();
        currentUser.clear();
        await goto(routes.home());
    }
</script>

<main class="flex min-h-screen w-full justify-center p-4">
    {#if user}
        <div class="flex w-full max-w-md flex-col space-y-4 py-8" in:fade={{ duration: 200 }}>
            <div class="flex flex-col items-center space-y-3 rounded-box bg-base-200 p-4 shadow">
                <AvatarPicker {user} />
                {#if editingName}
                    <form class="flex w-full flex-row space-x-2" onsubmit={saveName} in:fade={{ duration: 150 }}>
                        <input
                            class="input flex-1"
                            bind:value={name}
                            minlength="3"
                            maxlength="64"
                            required
                            autocomplete="name"
                        />
                        <button type="submit" class="btn btn-primary btn-square" disabled={busy} aria-label="Save name">
                            <Icon name="Check" />
                        </button>
                    </form>
                {:else}
                    <button
                        class="group flex flex-row items-center space-x-2 text-2xl"
                        onclick={() => (editingName = true)}
                    >
                        <span style:view-transition-name="name-{user.id}">{user.name}</span>
                        <span class="text-base-content/40 opacity-0 transition-opacity group-hover:opacity-100">
                            <Icon name="Pencil" size={16} />
                        </span>
                    </button>
                {/if}
                <span class="text-sm text-base-content/60">{user.email}</span>
            </div>

            {#if apps.length > 0}
                <section class="flex flex-col space-y-2 rounded-box bg-base-200 p-4 shadow" in:fade={{ duration: 200 }}>
                    <span class="text-lg">Your apps</span>
                    <div class="grid grid-cols-3 gap-3 md:grid-cols-4">
                        {#each apps as app (app.id)}
                            <a
                                href={app.launchUrl}
                                class="flex flex-col items-center space-y-2 rounded-box bg-base-300 p-3 text-center shadow transition-all duration-300 hover:scale-105"
                            >
                                <AppIcon url={app.imageUrl} name={app.name} size="large" />
                                <span class="w-full truncate text-sm">{app.name}</span>
                            </a>
                        {/each}
                    </div>
                </section>
            {/if}

            <section class="flex flex-col space-y-2 rounded-box bg-base-200 p-4 shadow">
                <div class="flex flex-row items-center justify-between">
                    <span class="text-lg">Passkeys</span>
                    <button class="btn btn-sm" onclick={addPasskey} disabled={busy}>
                        <Icon name="Plus" size={16} />
                        Add
                    </button>
                </div>
                {#each passkeys as passkey (passkey.credentialId)}
                    <div
                        class="flex flex-row items-center space-x-3 rounded-box bg-base-300 p-2 shadow"
                        animate:flip={{ duration: 250 }}
                        transition:slide={{ duration: 200 }}
                    >
                        <Icon name="UserKey" />
                        <span class="flex-1 text-sm">Added {dates.format(new Date(passkey.createdAt))}</span>
                        {#if user.admin || passkeys.length > 1}
                            <button
                                class="btn btn-ghost btn-sm btn-square"
                                onclick={() => removePasskey(passkey)}
                                aria-label="Remove passkey"
                            >
                                <Icon name="Trash" size={16} />
                            </button>
                        {/if}
                    </div>
                {:else}
                    <span class="text-sm text-base-content/60">No passkeys yet.</span>
                {/each}
            </section>

            {#if user.admin}
                <section class="flex flex-col space-y-2 rounded-box bg-base-200 p-4 shadow">
                    <span class="text-lg">Password</span>
                    <form class="flex flex-col space-y-2" onsubmit={changePassword}>
                        {#if user.hasPassword}
                            <Field
                                label="Current password"
                                type="password"
                                bind:value={passwordForm.draft.currentPassword}
                                errors={passwordForm.errors.currentPassword}
                                autocomplete="current-password"
                            />
                        {/if}
                        <Field
                            label="New password"
                            type="password"
                            bind:value={passwordForm.draft.newPassword}
                            bounds={PasswordChange.bounds.newPassword}
                            errors={passwordForm.errors.newPassword}
                            autocomplete="new-password"
                        />
                        <PasswordStrength password={passwordForm.draft.newPassword} />
                        <button type="submit" class="btn">
                            <Icon name="Lock" size={16} />
                            {user.hasPassword ? 'Change password' : 'Set password'}
                        </button>
                    </form>
                </section>
            {/if}

            <div class="flex flex-row space-x-2">
                {#if user.admin}
                    <a href={routes.admin()} class="btn btn-primary flex-1">
                        <Icon name="Shield" size={16} />
                        Admin panel
                    </a>
                {/if}
                <button class="btn flex-1" onclick={signOut}>
                    <Icon name="LogOut" size={16} />
                    Sign out
                </button>
            </div>
        </div>
    {:else}
        <span class="loading loading-spinner self-center"></span>
    {/if}
</main>
