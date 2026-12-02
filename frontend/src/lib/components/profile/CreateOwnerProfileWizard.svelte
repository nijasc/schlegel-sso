<script lang="ts">

    import Field from "#components/Field.svelte";
    import {formState} from "#lib/api/form-state.svelte.ts";
    import {api, ProfileRequest} from "#api";

    const form = formState<ProfileRequest>(ProfileRequest.empty(), {validate: ProfileRequest.validate})
</script>

<form onsubmit={(event) => { event.preventDefault(); void form.submit((draft) => api.profiles.create(draft)); }}>
    <Field label="Name" bind:value={form.draft.name} bounds={ProfileRequest.bounds.name} errors={form.errors.name}/>
    <Field label="E-Mail" bind:value={form.draft.email} bounds={ProfileRequest.bounds.email} errors={form.errors.email}/>
    <Field label="Password" bind:value={form.draft.password} bounds={ProfileRequest.bounds.password} errors={form.errors.password}/>
    <Field label="Avatar" bind:value={form.draft.avatarUrl} bounds={ProfileRequest.bounds.avatarUrl} errors={form.errors.avatarUrl}/>
    <button type="submit" class="btn btn-primary">Create</button>
</form>
