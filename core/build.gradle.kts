import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.jvm)
}

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
  implementation(libs.kotlinx.coroutines.core)
  testImplementation(kotlin("test"))
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}

// Seznam vět pro nahrávky hlasu → tools/voice/phrases.txt (viz tools/voice/README.md).
tasks.register<Test>("exportVoicePhrases") {
  description = "Zapíše věty demo scénářů do tools/voice/phrases.txt"
  group = "iris"
  testClassesDirs = sourceSets["test"].output.classesDirs
  classpath = sourceSets["test"].runtimeClasspath
  filter { includeTestsMatching("cz.druheoci.core.VoicePhrasesExport") }
  systemProperty("iris.phrases.dir", rootProject.file("tools/voice").absolutePath)
  outputs.upToDateWhen { false }
  testLogging { showStandardStreams = true }
}
