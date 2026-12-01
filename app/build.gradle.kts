plugins {
    id("kotlin-conventions")
}

dependencies {
    api(projects.domain)
    testImplementation(projects.infrastructure)
    testImplementation(libs.kotlinx.coroutines.core)
}
