plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.termux"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    minSdk = 24
    manifestPlaceholders["TERMUX_PACKAGE_NAME"] = "com.ron.ide"
    manifestPlaceholders["TERMUX_APP_NAME"] = "Termux"
    manifestPlaceholders["TERMUX_API_APP_NAME"] = "Termux:API"
    manifestPlaceholders["TERMUX_BOOT_APP_NAME"] = "Termux:Boot"
    manifestPlaceholders["TERMUX_FLOAT_APP_NAME"] = "Termux:Float"
    manifestPlaceholders["TERMUX_STYLING_APP_NAME"] = "Termux:Styling"
    manifestPlaceholders["TERMUX_TASKER_APP_NAME"] = "Termux:Tasker"
    manifestPlaceholders["TERMUX_WIDGET_APP_NAME"] = "Termux:Widget"
  }

  buildFeatures {
    buildConfig = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  implementation(libs.androidx.annotation)
  implementation("androidx.appcompat:appcompat:1.6.1")
  implementation("androidx.core:core:1.13.1")
  implementation("androidx.drawerlayout:drawerlayout:1.2.0")
  implementation("androidx.preference:preference:1.2.1")
  implementation("androidx.viewpager:viewpager:1.0.0")
  implementation("com.google.guava:guava:24.1-jre")
  implementation("io.noties.markwon:core:4.6.2")
  implementation("io.noties.markwon:ext-strikethrough:4.6.2")
  implementation("io.noties.markwon:linkify:4.6.2")
  implementation("io.noties.markwon:recycler:4.6.2")
  implementation(project(":terminal-view"))
  implementation(project(":termux-shared"))
}
