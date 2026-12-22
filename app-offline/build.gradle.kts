plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "org.openway.nav"
    compileSdk = 36
    defaultConfig {
        applicationId = "org.openway.nav.offline"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["openWayApplication"] = "org.openway.nav.OfflineApplication"
        manifestPlaceholders["openWayLabel"] = "OpenWay Nav Offline"
    }
    sourceSets["main"].apply {
        manifest.srcFile("../app/src/main/AndroidManifest.xml")
        java.srcDir("../app/src/main/java")
        assets.srcDirs("src/main/assets", "../app/src/main/assets")
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        debug { manifestPlaceholders["allowLocalHttp"] = "true" }
        release { manifestPlaceholders["allowLocalHttp"] = "false" }
    }
}


kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":shared"))
    implementation("io.github.rallista:valhalla-mobile:0.6.1")
    implementation("io.github.rallista:valhalla-models:0.5.0")
    implementation("io.github.rallista:valhalla-models-config:0.5.0")
    implementation("com.squareup.moshi:moshi-kotlin:1.15.1")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.compose.material3:material3")
    implementation("org.maplibre.gl:android-sdk:11.13.5")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
