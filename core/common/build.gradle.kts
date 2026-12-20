plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.kumpello.whereiseveryone.core.common"
}

dependencies {
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.test.junit)
}
