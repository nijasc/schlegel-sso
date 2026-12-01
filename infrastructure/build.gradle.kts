plugins {
    id("kotlin-conventions")
}

dependencies {
    api(projects.domain)
    implementation(libs.kotlinx.coroutines.core)
}
