plugins {
    id("com.android.application")
}

android {
    namespace = "com.revdex.aantik"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.revdex.aantik"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0-plus"

        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17", "-fvisibility=hidden")
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug { isMinifyEnabled = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA",
                "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*"
            )
        }
    }

    lint { abortOnError = false }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.activity:activity:1.9.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation("org.smali:dexlib2:2.5.2")
    implementation("com.github.REAndroid:ARSCLib:V1.3.8")
    implementation("com.google.guava:guava:33.2.1-android")
    implementation("net.lingala.zip4j:zip4j:2.11.5")
    implementation("com.github.Ferfalk:SimpleSearchView:0.2.1")
    implementation("com.android.tools.build:apksig:8.5.2")
}
