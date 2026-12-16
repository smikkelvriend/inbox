plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appVersion = providers.gradleProperty("appVersion").get()

// 1.2.3 -> 10203. Elke release krijgt zo een hogere versionCode, wat Android nodig heeft om een update te accepteren.
fun versionCodeOf(v: String): Int {
    val p = v.split(".").map { it.toInt() }
    require(p.size == 3) { "appVersion moet de vorm 1.2.3 hebben, niet $v" }
    return p[0] * 10000 + p[1] * 100 + p[2]
}

android {
    namespace = "com.smikkelvriend.inbox"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.smikkelvriend.inbox"
        minSdk = 26
        targetSdk = 35
        versionCode = versionCodeOf(appVersion)
        versionName = appVersion
        // Waar de app naar updates kijkt: alleen de releases van deze GitHub-repository.
        buildConfigField("String", "UPDATE_REPO", "\"smikkelvriend/inbox\"")
    }

    signingConfigs {
        // De release wordt in GitHub Actions ondertekend met de sleutel uit de repository-secrets.
        // Altijd dezelfde sleutel: anders weigert Android de update.
        create("release") {
            val store = System.getenv("INBOX_KEYSTORE")
            if (store != null) {
                storeFile = file(store)
                storePassword = System.getenv("INBOX_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("INBOX_KEY_ALIAS")
                keyPassword = System.getenv("INBOX_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (System.getenv("INBOX_KEYSTORE") != null) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    testOptions { unitTests.isIncludeAndroidResources = true }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
