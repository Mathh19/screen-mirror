import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing: env vars SM_* (CI, from GitHub Secrets) or keystore.properties at the repo root (local, gitignored).
// Without either, the release APK is left unsigned. See docs/RELEASE.md.
val localSigning = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun signingValue(key: String): String? = System.getenv("SM_$key") ?: localSigning.getProperty(key)

android {
    namespace = "io.screenmirror"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "io.screenmirror"
        minSdk = 29
        targetSdk = 35
        // The release workflow derives both from the git tag / run number.
        versionCode = (findProperty("sm.versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("sm.versionName") as String?) ?: "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    signingConfigs {
        create("release") {
            signingValue("KEYSTORE_FILE")?.let { storeFile = file(it) }
            storePassword = signingValue("KEYSTORE_PASSWORD")
            keyAlias = signingValue("KEY_ALIAS")
            keyPassword = signingValue("KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            if (signingValue("KEYSTORE_FILE") != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true // S-09
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt")) // keeps native methods
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("rustJniLibs").get().asFile)
}

// Builds native/ (Rust) for every ABI before the Android build. Requires: rustup targets + cargo-ndk.
val cargoBuild by tasks.registering(Exec::class) {
    workingDir = rootProject.file("native")
    environment("ANDROID_NDK_HOME", android.ndkDirectory.absolutePath)
    commandLine(
        "cargo", "ndk",
        "-t", "arm64-v8a", "-t", "armeabi-v7a", "-t", "x86_64",
        "-o", layout.buildDirectory.dir("rustJniLibs").get().asFile.absolutePath,
        "build", "--release", "--locked",
    )
}
// Satoshi (ITF Free Font License): embedding in our app is allowed, redistributing the files is not,
// so they are fetched from Fontshare at build time and never committed. Hash pinned (S-10).
val satoshiZip = layout.buildDirectory.file("downloads/satoshi.zip")
val satoshiSha256 = "4214cca9eeecf7700053afe61ba6327f15c06fd5e28c74a03209e82bff276d70"
val downloadSatoshi by tasks.registering {
    val out = satoshiZip.get().asFile
    outputs.file(out)
    onlyIf { !out.exists() }
    doLast {
        out.parentFile.mkdirs()
        uri("https://api.fontshare.com/v2/fonts/download/satoshi").toURL().openStream().use { i ->
            out.outputStream().use { i.copyTo(it) }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(out.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (digest != satoshiSha256) {
            out.delete()
            throw GradleException("Satoshi zip hash changed ($digest). Review the new release/license and update satoshiSha256.")
        }
    }
}
val satoshiFonts by tasks.registering(Copy::class) {
    dependsOn(downloadSatoshi)
    from(zipTree(satoshiZip)) {
        include("**/OTF/Satoshi-Regular.otf", "**/OTF/Satoshi-Medium.otf", "**/OTF/Satoshi-Bold.otf")
        eachFile { path = "font/" + name.lowercase().replace('-', '_') } // res names must be lowercase
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("generated/fontRes"))
}
android.sourceSets["main"].res.srcDir(layout.buildDirectory.dir("generated/fontRes").get().asFile)

tasks.named("preBuild") { dependsOn(cargoBuild, satoshiFonts) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    testImplementation("junit:junit:4.13.2")
}
