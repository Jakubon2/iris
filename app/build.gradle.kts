import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.android)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "cz.druheoci"
  compileSdk = 36

  defaultConfig {
    applicationId = "cz.druheoci"
    minSdk = 29
    targetSdk = 36
    versionCode = 1
    versionName = "0.1"

    // Developer Mode v Meta AI: atestace se nepoužívá, oba placeholdery stačí "0".
    manifestPlaceholders["mwdat_application_id"] = "0"
    manifestPlaceholders["mwdat_client_token"] = "0"

    // Jen ARM (skutečné telefony). Zmenší APK, x86 by bylo potřeba jen pro emulátor.
    ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
  }

  buildTypes {
    // Menší APK pro instalaci do telefonu: R8 zmenší kód, podepsáno debug klíčem.
    create("demo") {
      initWith(getByName("release"))
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("debug")
      matchingFallbacks += listOf("release")
    }
  }

  buildFeatures { compose = true }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
  implementation(project(":core"))
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.androidx.activity.compose)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.material3)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.biometric)
  implementation(libs.mlkit.barcode)
  implementation(libs.mwdat.core)
  implementation(libs.mwdat.camera)
  implementation(libs.mwdat.mockdevice)
}
