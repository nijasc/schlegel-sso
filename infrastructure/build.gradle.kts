plugins {
    id("kotlin-conventions")
}

dependencies {
    api(projects.domain)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.kotlin.datetime)
    implementation(libs.hikari)
    implementation(libs.postgresql)
    implementation(libs.flyway.core)
    implementation(libs.webauthn4j.core)
    runtimeOnly(libs.flyway.postgresql)
}
