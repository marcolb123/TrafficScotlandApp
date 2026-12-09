import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.android.libraries.mapsplatform.secrets.gradle.plugin)
}

android {
    namespace = "com.example.barot_marco_s2432621"
    compileSdk = 37

    val secretsFile = rootProject.file("secrets.properties")
    val secrets = Properties()
    if (secretsFile.exists()) {
        secretsFile.inputStream().use { secrets.load(it) }
    }

    defaultConfig {
        applicationId = "com.example.barot_marco_s2432621"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // "demo" runs from a bundled snapshot of the feed and needs no API credentials.
    // "live" downloads the real Traffic Scotland DATEX II feeds.
    flavorDimensions += "data"
    productFlavors {
        create("demo") {
            dimension = "data"
            versionNameSuffix = "-demo"
            buildConfigField("boolean", "DEMO_MODE", "true")
            buildConfigField("String", "CLIENT_ID", "\"\"")
            buildConfigField("String", "CLIENT_KEY", "\"\"")
        }
        create("live") {
            dimension = "data"
            buildConfigField("boolean", "DEMO_MODE", "false")
            buildConfigField("String", "CLIENT_ID", "\"${secrets.getProperty("CLIENT_ID", "")}\"")
            buildConfigField("String", "CLIENT_KEY", "\"${secrets.getProperty("CLIENT_KEY", "")}\"")
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.recyclerview)
    implementation(libs.swiperefreshlayout)
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location)
    implementation(libs.maps.utils)
    testImplementation(libs.junit)
    testImplementation(libs.kxml2)
    testImplementation(libs.xmlpull)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}

secrets {
    propertiesFileName = "secrets.properties"
    // Committed placeholder values so a fresh clone builds without any keys
    defaultPropertiesFileName = "secrets.defaults.properties"
    ignoreList.add("CLIENT_ID")
    ignoreList.add("CLIENT_KEY")
}
