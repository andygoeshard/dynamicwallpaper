plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrainsKotlinSerialization)
    kotlin("kapt")
}

// Crashlytics is applied only when google-services.json is present, so the
// project still builds without a Firebase project configured.
val hasGoogleServices = file("google-services.json").exists()
if (hasGoogleServices) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

android {
    namespace = "com.andyl.iris"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.andyl.iris"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.gradleProperty("appVersionCode").get().toInt()
        versionName = providers.gradleProperty("appVersionName").get()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // API keys moved from hardcoded to BuildConfig (set via gradle.properties or env)
        buildConfigField("String", "UNSPLASH_KEY", "\"${providers.gradleProperty("unsplashKey").orElse("HGwYWODpC40PFOh4hfaTEDEPmYjEHbyD4JCkaU4px6o").get()}\"")
        buildConfigField("String", "PEXELS_KEY", "\"${providers.gradleProperty("pexelsKey").orElse("ZRCMOMjMmu7CwGOApCse2ADHB1xpNhNjzCFbZXqUiy52Z0knB2WX2lO7").get()}\"")
        buildConfigField("String", "PIXABAY_KEY", "\"${providers.gradleProperty("pixabayKey").orElse("56042368-9ac229f439c251985951a5fb3").get()}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // R8 fullMode + optimized resource shrinking (requerido por Play para AGP 9)
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    // Play Console warning 3: "La reducción optimizada de recursos no está habilitada"
    // -> Se resuelve actualizando AGP a 9.0+ (libs.versions.toml: agp = "9.0.0") + Gradle 9.0
    //    y añadiendo:
    //    androidResources { enableOptimizedShrinking = true }
    // En AGP 8.13.2 esa DSL no existe; mantener isShrinkResources = true ya optimiza,
    // pero Play seguirá mostrando el warning hasta migrar a AGP 9.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    kapt(libs.androidx.room.compiler)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended")

    implementation(libs.androidx.navigation.compose)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.koin.androidx.workmanager)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.play.services.location)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.ui)
    implementation("io.coil-kt:coil-compose:2.5.0")
    implementation(libs.ui)
    implementation(libs.androidx.billing)
    implementation("sh.calvin.reorderable:reorderable:2.5.1")
    implementation("com.google.firebase:firebase-crashlytics:19.4.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")


    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

}