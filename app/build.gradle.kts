plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseSigningVariables = listOf(
    "LUNA_KEYSTORE_FILE", "LUNA_KEYSTORE_PASSWORD", "LUNA_KEY_ALIAS", "LUNA_KEY_PASSWORD",
)
val releaseSigningValues = releaseSigningVariables.associateWith { providers.environmentVariable(it).orNull }
val hasReleaseSigning = releaseSigningValues.values.any { it != null }
require(!hasReleaseSigning || releaseSigningValues.values.all { !it.isNullOrEmpty() }) {
    "Set all four signing variables (${releaseSigningVariables.joinToString()})."
}
val signReleaseWithDebugKey = providers.gradleProperty("signReleaseWithDebugKey").orNull?.let {
    requireNotNull(it.toBooleanStrictOrNull()) { "signReleaseWithDebugKey must be true or false." }
} ?: false
require(!hasReleaseSigning || !signReleaseWithDebugKey) {
    "Release credentials and debug signing cannot be combined."
}

android {
    namespace = "com.lunavista.app"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.lunavista.app"
        minSdk = 28
        targetSdk = 37
        versionCode = 20
        versionName = "1.0.1"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    if (hasReleaseSigning) {
        signingConfigs.create("release") {
            storeFile = rootProject.file(requireNotNull(releaseSigningValues["LUNA_KEYSTORE_FILE"]))
            storePassword = releaseSigningValues["LUNA_KEYSTORE_PASSWORD"]
            keyAlias = releaseSigningValues["LUNA_KEY_ALIAS"]
            keyPassword = releaseSigningValues["LUNA_KEY_PASSWORD"]
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = when {
                hasReleaseSigning -> signingConfigs.getByName("release")
                signReleaseWithDebugKey -> signingConfigs.getByName("debug")
                else -> null
            }
        }
    }
    lint { abortOnError = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
tasks.withType<Test>().configureEach {
    providers.environmentVariable("LUNA_ROBOLECTRIC_DIR").orNull?.let { root ->
        val sdks = rootProject.file("$root/sdk")
        systemProperty("robolectric.dependency.dir", sdks.absolutePath)
        systemProperty("robolectric.offline", "true")
        inputs.files(sdks).withPropertyName("robolectricSdks").withPathSensitivity(PathSensitivity.RELATIVE)
    }
    jvmArgs("--enable-native-access=ALL-UNNAMED", "--add-opens=java.base/java.lang=ALL-UNNAMED", "--add-opens=java.base/java.io=ALL-UNNAMED")
    if (name == "testDebugUnitTest") outputs.dir(layout.buildDirectory.dir("previews"))
    val renderOptions = listOf("gallery", "profileGarden", "profileBamboo", "profileScenes", "profileWeather", "profileRain")
    if (renderOptions.none { providers.gradleProperty(it).isPresent }) {
        useJUnit { excludeCategories("com.lunavista.app.RenderTool") }
    }
    for (option in renderOptions) {
        providers.gradleProperty(option).orNull?.let { systemProperty("vista.$option", it) }
    }
}
