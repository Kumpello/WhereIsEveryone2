plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.kumpello.whereiseveryone.location"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":data"))
    implementation(libs.androidx.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.play.services.location)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin)
    implementation(libs.timber)

    testImplementation(project(":core:testing"))
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
}
