plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.kumpello.whereiseveryone.core.ui"
    buildFeatures { compose = true }
}

dependencies {
    implementation(project(":core:common"))
    implementation(platform(libs.compose.bom))
    implementation(libs.bundles.compose.bom)
    implementation(libs.androidx.foundation.layout)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.ktx)
    implementation(libs.timber)

    testImplementation(project(":core:testing"))
    testImplementation(libs.turbine)
    debugImplementation(libs.compose.ui.tooling)
}
