plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.ub.bazar"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ub.bazar"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // "local": everything except Family Connect cloud sync; needs no account or key.
    // "family": adds Firebase (Auth, Firestore, FCM). Needs app/google-services.json; see docs/SETUP.md.
    flavorDimensions += "backend"
    productFlavors {
        create("local") {
            dimension = "backend"
            buildConfigField("boolean", "FAMILY_CLOUD", "false")
        }
        create("family") {
            dimension = "backend"
            buildConfigField("boolean", "FAMILY_CLOUD", "true")
            // Public URL of your own push relay (Cloudflare Worker). Not a secret. Empty = pushes disabled.
            buildConfigField("String", "PUSH_RELAY_URL", "\"${providers.gradleProperty("ubPushRelayUrl").getOrElse("")}\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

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

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    sourceSets {
        // Room schema JSON is used by migration tests.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

// Firebase is configured only when the owner supplied their own google-services.json (never committed).
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

ksp {
    // Room writes its database schema here so future migrations can be checked.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.compose.ui.core)
    implementation(libs.compose.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.core)
    debugImplementation(libs.compose.tooling)

    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.coroutines.android)
    implementation(libs.core.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime)

    // Firebase exists only in the "family" flavor.
    "familyImplementation"(platform(libs.firebase.bom))
    "familyImplementation"(libs.firebase.auth)
    "familyImplementation"(libs.firebase.firestore)
    "familyImplementation"(libs.firebase.messaging)
    "familyImplementation"(libs.coroutines.play)

    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.test.ext)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
