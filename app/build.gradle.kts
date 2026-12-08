plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// ---- Website URL (gradle.properties me se) -------------------------------
val siteUrl: String = (project.findProperty("siteUrl") as String?)?.trim().orEmpty()
if (!siteUrl.startsWith("https://") || siteUrl.contains("https://hotelkandilonline1.netlify.app/")) {
    throw GradleException(
        "gradle.properties me siteUrl apni Netlify website ka https:// URL set karo " +
            "(example: siteUrl=https://hotel-kandil.netlify.app/)"
    )
}

// ---- Signing (GitHub Secrets se; nahi mile to debug key se sign) ---------
val keystorePath: String? = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val hasReleaseKey = keystorePath != null && File(keystorePath).exists()

android {
    namespace = "com.hotelkandil.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.hotelkandil.app"
        minSdk = 24
        targetSdk = 34
        // Har GitHub build ka number badhta hai, taaki naya APK purane ke upar install ho sake
        val build = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionCode = build
        versionName = "1.0.$build"
        buildConfigField("String", "SITE_URL", "\"$siteUrl\"")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = File(keystorePath!!)
                storePassword = System.getenv("REDSOHEL1")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("Redsohel1")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
