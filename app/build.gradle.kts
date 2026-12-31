plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
}

android {
  namespace = "com.magdytawfik.ghiras"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.magdytawfik.ghiras"
    minSdk = 26
    targetSdk = 36
    versionCode = 1
    versionName = "1.0.0"
    resourceConfigurations += listOf("ar", "en")
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      isShrinkResources = false
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  kotlin { jvmToolchain(17) }

  // large text assets stay compressed (JS is text and deflates well)
  androidResources { noCompress += listOf("webp", "woff2", "png", "js") }

  val signFile = providers.environmentVariable("GHIRAS_KEYSTORE").orNull
  if (signFile != null) {
    signingConfigs.create("production") {
      storeFile = file(signFile)
      storePassword = providers.environmentVariable("GHIRAS_KEYSTORE_PASSWORD").get()
      keyAlias = "ghiras"
      keyPassword = storePassword
    }
    buildTypes.getByName("release").signingConfig = signingConfigs.getByName("production")
  }

  packaging { resources.excludes += setOf("META-INF/*.version") }
}

dependencies {
  implementation("androidx.core:core-ktx:1.17.0")
  implementation("androidx.activity:activity-ktx:1.11.0")
  implementation("androidx.webkit:webkit:1.14.0")
  androidTestImplementation("androidx.test.ext:junit:1.3.0")
  androidTestImplementation("androidx.test:runner:1.7.0")
  androidTestImplementation("androidx.test:core-ktx:1.7.0")
  testImplementation("junit:junit:4.13.2")
}
