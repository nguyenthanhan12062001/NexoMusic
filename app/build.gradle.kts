import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import groovy.json.JsonSlurper
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val versionJsonFile = rootProject.layout.projectDirectory.file("version.json")
val versionJsonText = providers.fileContents(versionJsonFile).asText.get()

@Suppress("UNCHECKED_CAST")
val versionData = JsonSlurper().parseText(versionJsonText) as Map<String, Any>
val requestedChannel =
  providers.gradleProperty("channel").orElse(versionData["activeChannel"].toString()).get()

@Suppress("UNCHECKED_CAST")
val channelBlock =
  (versionData[requestedChannel]
    ?: throw GradleException("Unknown channel '$requestedChannel' in version.json"))
    as Map<String, Any>

val resolvedAppId = versionData["appId"].toString()
val resolvedVersionCode = (channelBlock["versionCode"] as Number).toInt()
val resolvedVersionName = channelBlock["versionName"].toString()
val distributionChannel =
  providers.gradleProperty("distribution").orElse("github").get().lowercase()
val isPlayDistribution = distributionChannel == "play"

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = resolvedAppId
    minSdk = 24
    targetSdk = 36
    versionCode = resolvedVersionCode
    versionName = resolvedVersionName

    buildConfigField("boolean", "SELF_UPDATE_ENABLED", (!isPlayDistribution).toString())
    buildConfigField("String", "DISTRIBUTION_CHANNEL", "\"$distributionChannel\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  sourceSets {
    if (!isPlayDistribution) {
      getByName("debug") {
        manifest.srcFile("src/github/AndroidManifest.xml")
      }
      getByName("release") {
        manifest.srcFile("src/github/AndroidManifest.xml")
      }
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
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

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

abstract class ValidateAppVersionTask @Inject constructor(private val execOps: ExecOperations) :
  DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val scriptFile: RegularFileProperty

  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val versionFile: RegularFileProperty

  @get:Input
  @get:Optional
  abstract val requireGitHistory: Property<Boolean>

  @TaskAction
  fun validate() {
    val argsList = mutableListOf(scriptFile.get().asFile.absolutePath, "--version-file", versionFile.get().asFile.absolutePath)
    if (requireGitHistory.getOrElse(false)) {
      argsList.add("--require-git-history")
    }
    execOps.exec {
      commandLine("python3", *argsList.toTypedArray())
    }
  }
}

abstract class GenerateChangelogTask @Inject constructor(private val execOps: ExecOperations) :
  DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val scriptFile: RegularFileProperty

  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val versionFile: RegularFileProperty

  @get:Input
  @get:Optional
  abstract val channelFilter: Property<String>

  @TaskAction
  fun generate() {
    val argsList = mutableListOf(scriptFile.get().asFile.absolutePath, "--version-file", versionFile.get().asFile.absolutePath)
    val ch = channelFilter.orNull
    if (!ch.isNullOrBlank()) {
      argsList.addAll(listOf("--channel", ch))
    }
    execOps.exec {
      commandLine("python3", *argsList.toTypedArray())
    }
  }
}

tasks.register<ValidateAppVersionTask>("validateAppVersion") {
  group = "verification"
  description = "Validates version.json rules, monotonic versionCode, and Git tag/history integrity."
  scriptFile.set(rootProject.layout.projectDirectory.file("scripts/ci/validate_versions.py"))
  versionFile.set(versionJsonFile)
  requireGitHistory.set(
    providers.gradleProperty("requireGitHistory").map { it.toBoolean() }.orElse(false)
  )
}

tasks.register<GenerateChangelogTask>("generateChangelog") {
  group = "documentation"
  description = "Generates CHANGELOG.md from version.json and Git history without mixing Beta into Stable."
  scriptFile.set(rootProject.layout.projectDirectory.file("scripts/ci/generate_changelog.py"))
  versionFile.set(versionJsonFile)
  channelFilter.set(providers.gradleProperty("changelogChannel").orElse(""))
}

abstract class PlayComplianceCheckTask @Inject constructor(private val execOps: ExecOperations) :
  DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val scriptFile: RegularFileProperty

  @get:Input
  abstract val distribution: Property<String>

  @TaskAction
  fun verify() {
    execOps.exec {
      commandLine(
        "python3",
        scriptFile.get().asFile.absolutePath,
        "--distribution",
        distribution.get(),
      )
    }
  }
}

tasks.register<PlayComplianceCheckTask>("validatePlayCompliance") {
  group = "verification"
  description = "Runs pre-submission Google Play policy & compliance checks against manifest, metadata, and code."
  scriptFile.set(rootProject.layout.projectDirectory.file("scripts/ci/play_compliance_check.py"))
  distribution.set(distributionChannel)
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.appcompat)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.media3.common)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.session)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
