plugins {
    id("convention.android.feature")
}

// Common feature dependencies come from the convention plugin (build-logic).
dependencies {
    implementation(project(":core:codec"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
