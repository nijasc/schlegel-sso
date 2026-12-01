<script lang="ts">
    import type {PageProps} from "./$types"
    import Icon from "#icon";
    import {routes} from "#routes";

    let {data}: PageProps = $props()
</script>

<main class="flex justify-center space-y-4 flex-col items-center w-screen min-h-screen">
    <pre class="max-w-3xl">{JSON.stringify(data, null, 2)}</pre>
    <span class="text-xl">Select a profile</span>
    <div class="grid grid-cols-1 md:grid-cols-4 gap-4 w-full px-8 md:w-fit">
        {#each data.profiles as profile}
            <a href={routes.home()}
               class="flex flex-row md:flex-col space-x-4 md:space-x-0 md:space-y-3 p-4 bg-base-200 text-center text-lg rounded-box md:w-fit w-full">
                <img class="md:w-32 md:h-32 h-16 w-16 rounded-box" alt={profile.name + " Avatar"}
                     src={profile.avatarUrl}>
                <span>{profile.name}</span>
            </a>
        {/each}
        <a class="flex flex-row md:flex-col space-x-4 md:space-x-0 md:space-y-4 p-4 bg-base-200 text-center text-lg rounded-box md:w-fit w-full"
           href={routes.profileCreate()}>
            <div class="w-16 h-16 md:h-32 md:w-32 rounded-box bg-base-300 flex justify-center items-center">
                <Icon name="Plus"/>
            </div>
            <span>Create</span>
        </a>
    </div>
</main>
