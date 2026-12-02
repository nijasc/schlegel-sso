<script lang="ts">
    import Field from '#components/Field.svelte';
    import PasswordStrength from '#components/PasswordStrength.svelte';
    import Icon from '#icon';
    import { formState } from '#lib/api/form-state.svelte.ts';
    import { api, OwnerRequest } from '#api';
    import { continueAs } from '#lib/session.ts';

    const form = formState<OwnerRequest>(OwnerRequest.empty(), { validate: OwnerRequest.validate });
</script>

<main class="flex min-h-screen w-full items-center justify-center p-4">
    <form
        class="flex w-full max-w-sm flex-col space-y-3 rounded-box bg-base-200 p-4 shadow"
        onsubmit={(event) => {
            event.preventDefault();
            void form.submit(async (draft) => continueAs(await api.profiles.create(draft)));
        }}
    >
        <div class="flex flex-col items-center space-y-1 text-center">
            <Icon name="Crown" />
            <span class="text-2xl">Welcome</span>
            <span class="text-sm text-base-content/60">
                Create the owner profile. It manages users, groups and apps.
            </span>
        </div>
        <Field
            label="Name"
            bind:value={form.draft.name}
            bounds={OwnerRequest.bounds.name}
            errors={form.errors.name}
            autocomplete="name"
        />
        <Field
            label="E-Mail"
            type="email"
            bind:value={form.draft.email}
            bounds={OwnerRequest.bounds.email}
            errors={form.errors.email}
            autocomplete="email"
        />
        <Field
            label="Password"
            type="password"
            bind:value={form.draft.password}
            bounds={OwnerRequest.bounds.password}
            errors={form.errors.password}
            autocomplete="new-password"
        />
        <PasswordStrength password={form.draft.password} />
        <button type="submit" class="btn btn-primary w-full">
            <Icon name="ArrowRight" />
            Continue
        </button>
    </form>
</main>
