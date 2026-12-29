plugins {
    id("convention.android.feature")
}

// Common feature dependencies come from the convention plugin (build-logic).
dependencies {
    implementation(libs.androidx.activity.compose)
}
