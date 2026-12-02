plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.termux.shared"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    minSdk = 24
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  implementation("androidx.appcompat:appcompat:1.6.1")
  implementation(libs.androidx.annotation)
  implementation("androidx.core:core:1.13.1")
  implementation("com.google.android.material:material:1.12.0")
  implementation("com.google.guava:guava:24.1-jre")
  implementation("io.noties.markwon:core:4.6.2")
  implementation("io.noties.markwon:ext-strikethrough:4.6.2")
  implementation("io.noties.markwon:linkify:4.6.2")
  implementation("io.noties.markwon:recycler:4.6.2")
  implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
  implementation("androidx.window:window:1.0.0-alpha09")
  implementation("commons-io:commons-io:2.5")
  implementation(project(":terminal-view"))
}
