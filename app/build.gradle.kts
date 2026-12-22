plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "org.openway.nav"
    compileSdk = 36
    defaultConfig {
        applicationId = "org.openway.nav"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        manifestPlaceholders["openWayApplication"] = "android.app.Application"
        manifestPlaceholders["openWayLabel"] = "OpenWay Nav"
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

tasks.withType<Test>().configureEach {
    val scenario = rootProject.layout.projectDirectory.file("tests/fixtures/simulation.properties")
    inputs.file(scenario)
    systemProperty("openway.simulation.fixture", scenario.asFile.absolutePath)
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":shared"))
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.compose.material3:material3")
    implementation("org.maplibre.gl:android-sdk:11.13.5")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
