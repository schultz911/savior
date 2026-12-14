plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
}

// Resolve AGP's default ProGuard file under the same directory as extractProguardFiles.
val optimizedSmoke = providers.gradleProperty("optimizedSmoke").orNull == "true"
if (optimizedSmoke) layout.buildDirectory.set(layout.projectDirectory.dir("build/optimizedSmoke"))

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.spendtracker.spndtr"
    minSdk = 24
    targetSdk = 36
    versionCode = 53
    versionName = "3.2.3"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    val releaseKeystorePath = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
    if (releaseKeystorePath != null) {
      val uploadKeystore = file(releaseKeystorePath)
      require(uploadKeystore.isFile) { "KEYSTORE_PATH must point to the release keystore." }
      val releaseStorePassword = System.getenv("STORE_PASSWORD")
      val releaseKeyPassword = System.getenv("KEY_PASSWORD")
      require(!releaseStorePassword.isNullOrBlank() && !releaseKeyPassword.isNullOrBlank()) {
        "STORE_PASSWORD and KEY_PASSWORD are required when KEYSTORE_PATH is set."
      }
      create("release") {
        storeFile = uploadKeystore
        storePassword = releaseStorePassword
        keyAlias = "upload"
        keyPassword = releaseKeyPassword
      }
    }
    val localDebugKeystore = file("${rootDir}/debug.keystore")
    if (localDebugKeystore.exists()) {
      create("debugConfig") {
        storeFile = localDebugKeystore
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
      }
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      val releaseSigning = signingConfigs.findByName("release")
      val allowDebugReleaseSigning =
        project.findProperty("allowDebugReleaseSigning")?.toString()?.toBoolean() == true
      signingConfig = if (releaseSigning != null && releaseSigning.storeFile?.exists() == true) {
        releaseSigning
      } else if (allowDebugReleaseSigning) {
        signingConfigs.findByName("debugConfig") ?: signingConfigs.getByName("debug")
      } else {
        null
      }
    }
    debug {
      signingConfig = signingConfigs.findByName("debugConfig") ?: signingConfigs.getByName("debug")
    }
  }
  // Run the optimized test only with a disposable debug signature.
  if (optimizedSmoke) {
    require(System.getenv("KEYSTORE_PATH").isNullOrBlank()) { "Use a test key for the smoke test." }
    testBuildType = "release"
    sourceSets.getByName("release").kotlin.directories.add("src/optimizedSmoke/java")
    buildTypes.getByName("release").apply {
      signingConfig = signingConfigs.getByName("debug")
      applicationIdSuffix = ".smoke"
      proguardFiles("src/optimizedSmoke/probe.pro")
      testProguardFiles("src/androidTestRelease/test.pro")
    }
    sourceSets.getByName("androidTest").apply {
      java.directories.clear()
      kotlin.directories.clear()
    }
    defaultConfig.testInstrumentationRunnerArguments["class"] = "com.example.OptimizedSmokeTest"
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

configurations.matching { it.name == "releaseRuntimeClasspath" }.configureEach {
  resolutionStrategy.activateDependencyLocking()
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.fragment.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.work.runtime)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.converter.moshi)
  implementation(libs.okhttp)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}
