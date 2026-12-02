plugins {
    id("ktor-routes-conventions")
}

dependencies {
    api(projects.app)
    api(libs.ktor.server.core)
    api(libs.ktor.svelte.server)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.rate.limit)
}
