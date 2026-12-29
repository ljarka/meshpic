plugins {
    id("convention.android.library")
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

dependencies {
    api(project(":core:model"))
    implementation(libs.meshtastic.core)
    implementation(libs.meshtastic.ble)
    implementation(libs.androidx.core.ktx)
    ksp(libs.hilt.android.compiler)
    implementation(libs.hilt.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.meshtastic.testing.jvm) { isTransitive = false }
    // Only for UsbRadioCheck: reads a real radio plugged into the computer.
    // The JVM variant, without its dependencies: the Android ones are already here.
    testImplementation(libs.meshtastic.serial.jvm) { isTransitive = false }
    testImplementation(libs.jserialcomm)
}
