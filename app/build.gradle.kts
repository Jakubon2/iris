import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.android)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.roborazzi)
}

android {
  // Screenshot testy na JVM (Robolectric + Roborazzi): ./gradlew :app:recordRoborazziDebug
  testOptions { unitTests { isIncludeAndroidResources = true } }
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
    // ČS sandbox (stretch): klíč a token jen v local.properties, nikdy v repu.
    val local = Properties().apply {
      val f = rootProject.file("local.properties")
      if (f.exists()) f.inputStream().use { load(it) }
    }
    buildConfigField("String", "CSAS_API_KEY", "\"${local.getProperty("csas.apiKey", "")}\"")
    buildConfigField("String", "CSAS_CLIENT_ID", "\"${local.getProperty("csas.clientId", "")}\"")
    buildConfigField("String", "CSAS_CLIENT_SECRET", "\"${local.getProperty("csas.clientSecret", "")}\"")
    buildConfigField("String", "CSAS_ACCESS_TOKEN", "\"${local.getProperty("csas.accessToken", "")}\"")
    buildConfigField("boolean", "CSAS_SANDBOX", "${local.getProperty("csas.sandbox", "true")}")
    // Hlas ElevenLabs (online, jen s demo účtem – viz CloudVoicePolicy). Prázdný klíč = jen místní hlas.
    buildConfigField("String", "ELEVENLABS_API_KEY", "\"${local.getProperty("elevenlabs.apiKey", "")}\"")
    buildConfigField("String", "ELEVENLABS_VOICE_ID", "\"${local.getProperty("elevenlabs.voiceId", "")}\"")
    buildConfigField("String", "ELEVENLABS_MODEL", "\"${local.getProperty("elevenlabs.liveModel", "eleven_flash_v2_5")}\"")
    // AI asistent (QuestionRouter): klíč jen v local.properties, nikdy v repu ani v logu.
    buildConfigField("String", "ANTHROPIC_API_KEY", "\"${local.getProperty("anthropic.apiKey", "")}\"")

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

  buildFeatures {
    compose = true
    buildConfig = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
  testImplementation(libs.junit)
  testImplementation(libs.robolectric)
  // Jen testy: ZXing jako náhrada ML Kitu (ten na JVM neběží) při měření čitelnosti QR z dálky.
  testImplementation("com.google.zxing:core:3.5.3")
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.androidx.test.junit)
  testImplementation(platform(libs.androidx.compose.bom))
  testImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(platform(libs.androidx.compose.bom))
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  implementation(project(":core"))
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.androidx.activity.compose)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.material3)
  implementation("androidx.compose.material:material-icons-core")
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.biometric)
  implementation(libs.mlkit.barcode)
  implementation(libs.mlkit.text)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.mwdat.core)
  implementation(libs.mwdat.camera)
  implementation(libs.mwdat.mockdevice)
  implementation(libs.mwdat.inputs) // Inputs (beta): dvojí ťuknutí na dotykové ploše = InputEvent.Select
  implementation(libs.anthropic.java)
}
