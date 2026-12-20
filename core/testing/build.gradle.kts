plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.kumpello.whereiseveryone.core.testing"
}

dependencies {
    api(libs.test.junit)
    api(libs.coroutines.test)
}
