plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.kumpello.whereiseveryone.data"
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core:common"))
    implementation(libs.retrofit2)
    implementation(libs.room.runtime)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.retrofit2.converter.moshi)
    implementation(libs.bundles.moshi)
    implementation(libs.okhttp)
    implementation(libs.room.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.ktx)
    implementation(libs.androidx.datastore)
    implementation(libs.tink.android)
    implementation(libs.play.services.appset)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin)
    implementation(libs.timber)
    ksp(libs.room.compiler)
    ksp(libs.moshi.kotlin.codegen)

    testImplementation(project(":core:testing"))
    testImplementation(libs.test.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    androidTestImplementation(libs.android.test.junit)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.coroutines.test)
}
