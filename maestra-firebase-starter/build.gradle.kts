plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

apply(from = "../modulesCommon.gradle")

android {
    namespace = "io.maestra.maestra_firebase_starter"

    defaultConfig {
        consumerProguardFiles(
            "consumer-rules.pro",
            "../proguard/proguard-firebase.pro"
        )
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    api(project(path = ":maestra-firebase"))
    implementation(project(path = ":sdk"))
    implementation(project(path = ":maestra-sdk-starter-core"))

    // Firebase messaging
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
}
