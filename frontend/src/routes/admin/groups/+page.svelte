<script lang="ts">
    import { api, Permissions, type AppDto, type GrantDto, type GroupDto, type UserSummary } from '#api';
    import Icon from '#icon';
    import { confirmed } from '#lib/ktor-svelte/confirm.ts';
    import { toast } from '#lib/ktor-svelte/toasts.ts';
    import Avatar from '#lib/components/common/Avatar.svelte';
    import AppIcon from '#lib/components/common/AppIcon.svelte';
    import { onMount } from 'svelte';
    import { flip } from 'svelte/animate';
    import { fade, slide } from 'svelte/transition';

    let groups = $state<GroupDto[]>([]);
    let users = $state<UserSummary[]>([]);
    let apps = $state<AppDto[]>([]);
    let open = $state<string | null>(null);
    let grants = $state<GrantDto[]>([]);
    let draftName = $state('');
    let draftMembers = $state<string[]>([]);
    let newName = $state('');

    const permissionChoices = [
        { value: Permissions.USER, label: 'User' },
        { value: Permissions.ADMIN, label: 'Admin' }
    ];

    onMount(async () => {
        [groups, users, apps] = await Promise.all([api.admin.getGroups(), api.admin.getUsers(), api.admin.getApps()]);
    });

    async function toggle(group: GroupDto) {
        if (open === group.id) {
            open = null;
            return;
        }
        draftName = group.name;
        draftMembers = [...group.members];
        grants = await api.admin.getGroupsGrants(group.id);
        open = group.id;
    }

    async function create(event: SubmitEvent) {
        event.preventDefault();
        const group = await api.admin.groups({ name: newName, members: [] });
        groups = [...groups, group].sort((a, b) => a.name.localeCompare(b.name));
        newName = '';
        await toggle(group);
    }

    async function save(group: GroupDto) {
        const saved = await api.admin.putGroups(group.id, { name: draftName, members: draftMembers });
        groups = groups.map((it) => (it.id === saved.id ? saved : it));
        toast('Group saved.', { kind: 'success' });
    }

    function remove(group: GroupDto) {
        return confirmed(
            `Delete ${group.name}?`,
            async () => {
                await api.admin.deleteGroups(group.id);
                groups = groups.filter((it) => it.id !== group.id);
                if (open === group.id) open = null;
            },
            { details: 'Its members lose the access this group gives them.', danger: true, confirm: 'Delete' }
        );
    }

    function toggleMember(id: string) {
        draftMembers = draftMembers.includes(id) ? draftMembers.filter((it) => it !== id) : [...draftMembers, id];
    }

    function grantOf(app: AppDto): GrantDto | undefined {
        return grants.find((it) => it.appId === app.id);
    }

    async function setGrant(group: GroupDto, app: AppDto, access: boolean, permissions: Permissions[]) {
        await api.admin.putGroupsGrants(group.id, app.id, { access, permissions });
        grants = access
            ? [...grants.filter((it) => it.appId !== app.id), { appId: app.id, permissions }]
            : grants.filter((it) => it.appId !== app.id);
    }

    function togglePermission(group: GroupDto, app: AppDto, permission: Permissions) {
        const current = grantOf(app)?.permissions ?? [];
        const next = current.includes(permission)
            ? current.filter((it) => it !== permission)
            : [...current, permission];
        return setGrant(group, app, true, next);
    }
</script>

<section class="flex flex-col space-y-2" in:fade={{ duration: 200 }}>
    <form class="flex flex-row space-x-2" onsubmit={create}>
        <input class="input flex-1" placeholder="New group" bind:value={newName} maxlength="64" required />
        <button type="submit" class="btn btn-primary" disabled={newName.trim().length === 0}>
            <Icon name="Plus" size={16} />
            Create
        </button>
    </form>
    {#each groups as group (group.id)}
        <div class="flex flex-col rounded-box bg-base-200 shadow" animate:flip={{ duration: 250 }}>
            <button class="flex flex-row items-center space-x-3 p-3 text-left" onclick={() => toggle(group)}>
                <Icon name="Boxes" size={16} />
                <span class="flex-1">{group.name}</span>
                <span class="text-sm text-base-content/60">
                    {group.members.length}
                    {group.members.length === 1 ? 'member' : 'members'}
                </span>
                <span class="transition-transform duration-300" class:rotate-90={open === group.id}>
                    <Icon name="ChevronRight" size={16} />
                </span>
            </button>
            {#if open === group.id}
                <div class="flex flex-col space-y-4 border-t border-base-300 p-3" transition:slide={{ duration: 250 }}>
                    <div class="flex flex-col space-y-2">
                        <span class="text-sm text-base-content/60">Name and members</span>
                        <input class="input w-full" bind:value={draftName} maxlength="64" required />
                        <div class="flex flex-wrap gap-2">
                            {#each users as user (user.id)}
                                <button
                                    class="flex flex-row items-center space-x-2 rounded-box border p-1 pr-3 transition-all duration-200"
                                    class:border-primary={draftMembers.includes(user.id)}
                                    class:border-base-300={!draftMembers.includes(user.id)}
                                    class:opacity-50={!draftMembers.includes(user.id)}
                                    onclick={() => toggleMember(user.id)}
                                    aria-pressed={draftMembers.includes(user.id)}
                                >
                                    <Avatar url={user.avatarUrl} name={user.name} size="small" />
                                    <span class="text-sm">{user.name}</span>
                                </button>
                            {/each}
                        </div>
                        <div class="flex flex-row justify-between">
                            <button class="btn btn-ghost btn-sm" onclick={() => remove(group)}>
                                <Icon name="Trash" size={16} />
                                Delete group
                            </button>
                            <button
                                class="btn btn-primary btn-sm"
                                onclick={() => save(group)}
                                disabled={draftName.trim().length === 0}
                            >
                                <Icon name="Check" size={16} />
                                Save
                            </button>
                        </div>
                    </div>
                    <div class="flex flex-col space-y-2">
                        <span class="text-sm text-base-content/60">Apps</span>
                        {#each apps as app (app.id)}
                            {@const grant = grantOf(app)}
                            <div class="flex flex-col space-y-2 rounded-box bg-base-300 p-2">
                                <label class="flex cursor-pointer flex-row items-center space-x-3">
                                    <input
                                        type="checkbox"
                                        class="toggle toggle-sm"
                                        checked={!!grant}
                                        onchange={(event) =>
                                            setGrant(group, app, event.currentTarget.checked, [Permissions.USER])}
                                    />
                                    <AppIcon url={app.imageUrl} name={app.name} />
                                    <span class="flex-1">{app.name}</span>
                                </label>
                                {#if grant}
                                    <div class="flex flex-wrap gap-2 pl-12" transition:slide={{ duration: 200 }}>
                                        {#each permissionChoices as choice (choice.value)}
                                            <button
                                                class="badge cursor-pointer transition-colors duration-200"
                                                class:badge-primary={grant.permissions.includes(choice.value)}
                                                class:badge-ghost={!grant.permissions.includes(choice.value)}
                                                onclick={() => togglePermission(group, app, choice.value)}
                                                aria-pressed={grant.permissions.includes(choice.value)}
                                            >
                                                {choice.label}
                                            </button>
                                        {/each}
                                    </div>
                                {/if}
                            </div>
                        {:else}
                            <span class="text-sm text-base-content/60">No apps yet.</span>
                        {/each}
                    </div>
                </div>
            {/if}
        </div>
    {:else}
        <span class="text-sm text-base-content/60">No groups yet. Groups give their members access to apps.</span>
    {/each}
</section>
