<script lang="ts">
    import { api, currentUser, UserRequest, type IssuedPasswordAnswer, type UserSummary } from '#api';
    import Field from '#components/Field.svelte';
    import Icon from '#icon';
    import { formState } from '#lib/api/form-state.svelte.ts';
    import { confirmed } from '#lib/ktor-svelte/confirm.ts';
    import Avatar from '#lib/components/common/Avatar.svelte';
    import Dialog from '#lib/components/common/Dialog.svelte';
    import Secret from '#lib/components/common/Secret.svelte';
    import { onMount } from 'svelte';
    import { flip } from 'svelte/animate';
    import { fade } from 'svelte/transition';

    let users = $state<UserSummary[]>([]);
    let editing = $state<UserSummary | null>(null);
    let formOpen = $state(false);
    let issued = $state<IssuedPasswordAnswer | null>(null);
    let issuedOpen = $state(false);

    const form = formState<UserRequest>(UserRequest.empty(), { validate: UserRequest.validate });

    onMount(async () => {
        users = await api.admin.getUsers();
    });

    function openForm(user: UserSummary | null) {
        editing = user;
        form.reset(user ? { name: user.name, email: user.email, admin: user.admin } : UserRequest.empty());
        formOpen = true;
    }

    function showPassword(answer: IssuedPasswordAnswer) {
        issued = answer;
        issuedOpen = true;
    }

    async function save(event: SubmitEvent) {
        event.preventDefault();
        const target = editing;
        if (target) {
            const saved = await form.submit((draft) => api.admin.putUsers(target.id, draft));
            if (!saved) return;
            users = users.map((it) => (it.id === saved.id ? saved : it));
        } else {
            const created = await form.submit((draft) => api.admin.users(draft));
            if (!created) return;
            users = [...users, created.user].sort((a, b) => a.name.localeCompare(b.name));
            showPassword(created);
        }
        formOpen = false;
    }

    function reset(user: UserSummary) {
        return confirmed(
            `Reset ${user.name}?`,
            async () => {
                const answer = await api.admin.usersReset(user.id);
                users = users.map((it) => (it.id === user.id ? answer.user : it));
                showPassword(answer);
            },
            {
                details: 'Their passkeys and sessions are removed and they get a new one-time password.',
                danger: true,
                confirm: 'Reset'
            }
        );
    }

    function remove(user: UserSummary) {
        return confirmed(
            `Delete ${user.name}?`,
            async () => {
                await api.admin.deleteUsers(user.id);
                users = users.filter((it) => it.id !== user.id);
            },
            { danger: true, confirm: 'Delete' }
        );
    }
</script>

<section class="flex flex-col space-y-2" in:fade={{ duration: 200 }}>
    <div class="flex flex-row items-center justify-between">
        <span class="text-xl">Users</span>
        <button class="btn btn-primary btn-sm" onclick={() => openForm(null)}>
            <Icon name="UserPlus" size={16} />
            New user
        </button>
    </div>
    {#each users as user (user.id)}
        <div
            class="flex flex-row items-center space-x-4 rounded-box bg-base-200 p-3 shadow"
            animate:flip={{ duration: 250 }}
        >
            <Avatar url={user.avatarUrl} name={user.name} admin={user.admin} size="small" />
            <div class="flex flex-1 flex-col overflow-hidden">
                <span class="truncate">{user.name}</span>
                <span class="truncate text-sm text-base-content/60">{user.email}</span>
            </div>
            <div class="hidden flex-row space-x-1 md:flex">
                {#if !user.setupComplete}
                    <span class="badge badge-warning badge-sm">Setup pending</span>
                {/if}
                <span class="badge badge-ghost badge-sm">
                    {user.passkeys}
                    {user.passkeys === 1 ? 'passkey' : 'passkeys'}
                </span>
            </div>
            <div class="flex flex-row">
                <button
                    class="btn btn-ghost btn-sm btn-square"
                    onclick={() => openForm(user)}
                    aria-label="Edit {user.name}"
                >
                    <Icon name="Pencil" size={16} />
                </button>
                {#if user.id !== currentUser.user?.id}
                    <button
                        class="btn btn-ghost btn-sm btn-square"
                        onclick={() => reset(user)}
                        aria-label="Reset {user.name}"
                    >
                        <Icon name="RotateCcw" size={16} />
                    </button>
                    <button
                        class="btn btn-ghost btn-sm btn-square"
                        onclick={() => remove(user)}
                        aria-label="Delete {user.name}"
                    >
                        <Icon name="Trash" size={16} />
                    </button>
                {/if}
            </div>
        </div>
    {/each}
</section>

<Dialog bind:open={formOpen} title={editing ? `Edit ${editing.name}` : 'New user'}>
    <form id="user-form" class="flex flex-col space-y-3" onsubmit={save}>
        <Field label="Name" bind:value={form.draft.name} bounds={UserRequest.bounds.name} errors={form.errors.name} />
        <Field
            label="E-Mail"
            type="email"
            bind:value={form.draft.email}
            bounds={UserRequest.bounds.email}
            errors={form.errors.email}
        />
        <label class="flex cursor-pointer flex-row items-center space-x-3">
            <input type="checkbox" class="toggle" bind:checked={form.draft.admin} />
            <span>Administrator</span>
        </label>
    </form>
    {#snippet actions()}
        <button class="btn btn-ghost" onclick={() => (formOpen = false)}>Cancel</button>
        <button class="btn btn-primary" type="submit" form="user-form">{editing ? 'Save' : 'Create'}</button>
    {/snippet}
</Dialog>

<Dialog bind:open={issuedOpen} title="One-time password">
    {#if issued}
        <span class="text-sm text-base-content/60">
            Give this password to {issued.user.name}. It is shown only once. After signing in they set up their profile
            and a passkey.
        </span>
        <Secret value={issued.password} />
    {/if}
    {#snippet actions()}
        <button class="btn btn-primary" onclick={() => (issuedOpen = false)}>Done</button>
    {/snippet}
</Dialog>
