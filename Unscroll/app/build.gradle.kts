import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing is read from keystore.properties (never committed).
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "app.unscroll"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.unscroll"
        minSdk = 29
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                // Sign with every scheme so all installers and scanners can verify it.
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        allWarningsAsErrors = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        // Make every security-related check fatal.
        fatal += setOf(
            "ExportedService", "ExportedReceiver", "ExportedContentProvider", "SetJavaScriptEnabled",
            "AllowBackup", "HardcodedDebugMode", "WorldReadableFiles", "WorldWriteableFiles",
            "UnprotectedSMSBroadcastReceiver", "UnsafeProtectedBroadcastReceiver", "InsecureBaseConfiguration",
            "UnspecifiedRegisterReceiverFlag", "PackageManagerGetSignatures", "TrustAllX509TrustManager",
        )
    }

    // No dependency metadata blob in the APK (it is only useful to Google Play).
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.dependency.repo.url", "https://repo1.maven.org/maven2")
                it.maxHeapSize = "2g"
                System.getProperty("unscroll.screenshots")?.let { v -> it.systemProperty("unscroll.screenshots", v) }
                it.systemProperty("unscroll.out", layout.buildDirectory.dir("screens").get().asFile.absolutePath)
            }
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
