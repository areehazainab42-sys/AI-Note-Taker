plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example.ainotetakerwithtranslation"
    compileSdk = 35

    val transcriptionEndpoint = providers
        .gradleProperty("TRANSCRIPTION_ENDPOINT")
        .orElse("https://nomi18401840--transcribe.modal.run")
        .get()

    val transcriptionApiKey = providers
        .gradleProperty("TRANSCRIPTION_API_KEY")
//        .gradleProperty("TRANSCRIPTION_API_KEY")
        .orElse("")
        .get()

    defaultConfig {
        applicationId = "com.example.ainotetakerwithtranslation"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "TRANSCRIPTION_ENDPOINT", "\"$transcriptionEndpoint\"")
        buildConfigField("String", "TRANSCRIPTION_API_KEY", "\"$transcriptionApiKey\"")
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Lifecycle components
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.lifecycle.livedata.ktx)

    // Navigation component
    implementation(libs.navigation.fragment.ktx)
    implementation(libs.navigation.ui.ktx)

    // Firebase BOM & AI
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)

    // Markdown rendering
    implementation(libs.markwon.core)
}