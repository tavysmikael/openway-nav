plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.openway.nav.car"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.openway.nav.car"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    flavorDimensions += "host"
    productFlavors {
        create("projected") {
            dimension = "host"
            applicationIdSuffix = ".projected"
        }
        create("automotive") {
            dimension = "host"
            applicationIdSuffix = ".automotive"
            minSdk = 29
        }
    }

    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":shared"))
    implementation("androidx.car.app:app:1.7.0")
    "projectedImplementation"("androidx.car.app:app-projected:1.7.0")
    "automotiveImplementation"("androidx.car.app:app-automotive:1.7.0")
    // Resolve the manifest-declared CarAppActivity's FragmentActivity superclass at compile time.
    "automotiveImplementation"("androidx.fragment:fragment:1.8.2")
}
