<script lang="ts">
    import { api, type AppDto, type AppSecretAnswer, type OidcInfo } from '#api';
    import Icon from '#icon';
    import { confirmed } from '#lib/ktor-svelte/confirm.ts';
    import AppImagePicker from '#lib/components/admin/AppImagePicker.svelte';
    import Dialog from '#lib/components/common/Dialog.svelte';
    import Secret from '#lib/components/common/Secret.svelte';
    import { onMount } from 'svelte';
    import { flip } from 'svelte/animate';
    import { fade } from 'svelte/transition';

    let apps = $state<AppDto[]>([]);
    let oidc = $state<OidcInfo | null>(null);
    let editing = $state<AppDto | null>(null);
    let formOpen = $state(false);
    let name = $state('');
    let redirectUris = $state('');
    let launchUrl = $state('');
    let secret = $state<AppSecretAnswer | null>(null);
    let secretOpen = $state(false);

    onMount(async () => {
        [apps, oidc] = await Promise.all([api.admin.getApps(), api.admin.getAppsOidc()]);
    });

    function openForm(app: AppDto | null) {
        editing = app;
        name = app?.name ?? '';
        redirectUris = app?.redirectUris.join('\n') ?? '';
        launchUrl = app?.launchUrl ?? '';
        formOpen = true;
    }

    function showSecret(answer: AppSecretAnswer) {
        secret = answer;
        secretOpen = true;
    }

    function replace(app: AppDto) {
        apps = apps.map((it) => (it.id === app.id ? app : it));
    }

    function request() {
        return {
            name,
            redirectUris: redirectUris.split(/\s+/).filter(Boolean),
            launchUrl: launchUrl.trim() || null
        };
    }

    async function save(event: SubmitEvent) {
        event.preventDefault();
        if (editing) {
            replace(await api.admin.putApps(editing.id, request()));
        } else {
            const created = await api.admin.apps(request());
            apps = [...apps, created.app].sort((a, b) => a.name.localeCompare(b.name));
            showSecret(created);
        }
        formOpen = false;
    }

    function rotate(app: AppDto) {
        return confirmed(`New secret for ${app.name}?`, async () => showSecret(await api.admin.appsSecret(app.id)), {
            details: 'The old secret stops working right away.',
            danger: true,
            confirm: 'Rotate'
        });
    }

    function remove(app: AppDto) {
        return confirmed(
            `Delete ${app.name}?`,
            async () => {
                await api.admin.deleteApps(app.id);
                apps = apps.filter((it) => it.id !== app.id);
            },
            { danger: true, confirm: 'Delete' }
        );
    }
</script>

<section class="flex flex-col space-y-2" in:fade={{ duration: 200 }}>
    {#if oidc}
        <div class="rounded-box bg-base-200 p-3 shadow">
            <Secret label="Discovery URL for your apps" value={oidc.discoveryUrl} />
        </div>
    {/if}
    <div class="flex flex-row items-center justify-between">
        <span class="text-xl">Apps</span>
        <button class="btn btn-primary btn-sm" onclick={() => openForm(null)}>
            <Icon name="Plus" size={16} />
            New app
        </button>
    </div>
    {#each apps as app (app.id)}
        <div class="flex flex-col space-y-3 rounded-box bg-base-200 p-3 shadow" animate:flip={{ duration: 250 }}>
            <div class="flex flex-row items-center space-x-3">
                <div class="flex flex-1 flex-col overflow-hidden">
                    <span class="truncate text-lg">{app.name}</span>
                    {#if app.launchUrl}
                        <a
                            href={app.launchUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            class="truncate text-sm text-base-content/60 underline"
                        >
                            {app.launchUrl}
                        </a>
                    {/if}
                </div>
                <button
                    class="btn btn-ghost btn-sm btn-square"
                    onclick={() => openForm(app)}
                    aria-label="Edit {app.name}"
                >
                    <Icon name="Pencil" size={16} />
                </button>
                <button
                    class="btn btn-ghost btn-sm btn-square"
                    onclick={() => rotate(app)}
                    aria-label="New secret for {app.name}"
                >
                    <Icon name="KeyRound" size={16} />
                </button>
                <button
                    class="btn btn-ghost btn-sm btn-square"
                    onclick={() => remove(app)}
                    aria-label="Delete {app.name}"
                >
                    <Icon name="Trash" size={16} />
                </button>
            </div>
            <AppImagePicker {app} onchange={replace} />
            <Secret label="Client ID" value={app.clientId} />
        </div>
    {:else}
        <span class="text-sm text-base-content/60">
            No apps yet. Add Jellyfin, Dokploy or anything that speaks OpenID Connect.
        </span>
    {/each}
</section>

<Dialog bind:open={formOpen} title={editing ? `Edit ${editing.name}` : 'New app'}>
    <form id="app-form" class="flex flex-col space-y-3" onsubmit={save}>
        <label class="flex flex-col space-y-1">
            <span class="text-sm">Name</span>
            <input class="input w-full" bind:value={name} maxlength="64" required />
        </label>
        <label class="flex flex-col space-y-1">
            <span class="text-sm">Redirect URLs</span>
            <textarea
                class="textarea w-full"
                rows="3"
                bind:value={redirectUris}
                placeholder="https://jellyfin.example.com/sso/OID/redirect/schlegel"
                required></textarea>
            <span class="text-xs text-base-content/60">One per line.</span>
        </label>
        <label class="flex flex-col space-y-1">
            <span class="text-sm">Launch URL</span>
            <input class="input w-full" type="url" bind:value={launchUrl} placeholder="https://jellyfin.example.com" />
            <span class="text-xs text-base-content/60">
                Shown in Your apps on the profile page. Leave empty to hide it.
            </span>
        </label>
    </form>
    {#snippet actions()}
        <button class="btn btn-ghost" onclick={() => (formOpen = false)}>Cancel</button>
        <button class="btn btn-primary" type="submit" form="app-form">{editing ? 'Save' : 'Create'}</button>
    {/snippet}
</Dialog>

<Dialog bind:open={secretOpen} title="Client secret">
    {#if secret}
        <span class="text-sm text-base-content/60">
            Copy the secret for {secret.app.name} now. It is shown only once.
        </span>
        <Secret label="Client ID" value={secret.app.clientId} />
        <Secret label="Client secret" value={secret.clientSecret} />
    {/if}
    {#snippet actions()}
        <button class="btn btn-primary" onclick={() => (secretOpen = false)}>Done</button>
    {/snippet}
</Dialog>
