import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipInputStream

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
// so they are fetched from Fontshare at build time and never committed (ADR-005).
// Each font file is pinned by SHA-256 (S-10); the zip itself is not, since its packaging may vary.
val satoshiFontHashes = mapOf(
    "Satoshi-Regular.otf" to "711c6243cdc5431f9cc966e4de18bfb940365bad81acffd1e7948dbe3f254386",
    "Satoshi-Medium.otf" to "93330866d109f6b2e298748958ec6fa4010cacef586783f281a0b268cab7fc6e",
    "Satoshi-Bold.otf" to "50e4f9b7c1864c50761d729d6001bfac708c80457fa6fc41559a8ab1bd2573ff",
)
fun satoshiResName(file: String) = file.lowercase().replace('-', '_') // res names must be lowercase
fun sha256Hex(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

val satoshiFonts by tasks.registering {
    val outDir = layout.buildDirectory.dir("generated/fontRes/font").get().asFile
    outputs.dir(outDir)
    onlyIf { satoshiFontHashes.keys.any { !File(outDir, satoshiResName(it)).exists() } }
    doLast {
        val zip = uri("https://api.fontshare.com/v2/fonts/download/satoshi").toURL().openConnection()
            .apply { setRequestProperty("User-Agent", "screen-mirror-build") }
            .getInputStream().use { it.readBytes() }
        if (zip.size < 4 || zip[0] != 'P'.code.toByte() || zip[1] != 'K'.code.toByte()) {
            throw GradleException("Fontshare did not return a zip (${zip.size} bytes): ${String(zip.copyOf(minOf(zip.size, 300)))}")
        }
        outDir.mkdirs()
        val found = mutableSetOf<String>()
        ZipInputStream(zip.inputStream()).use { zin ->
            generateSequence { zin.nextEntry }.forEach { entry ->
                val name = entry.name.substringAfterLast('/')
                val expected = satoshiFontHashes[name]
                if (expected != null && "/OTF/" in entry.name) {
                    val bytes = zin.readBytes()
                    val digest = sha256Hex(bytes)
                    if (digest != expected) {
                        throw GradleException("$name hash changed ($digest). Review the new Satoshi release/license and update satoshiFontHashes.")
                    }
                    File(outDir, satoshiResName(name)).writeBytes(bytes) // fixed names only: no zip-slip
                    found += name
                }
            }
        }
        val missing = satoshiFontHashes.keys - found
        if (missing.isNotEmpty()) throw GradleException("Satoshi zip is missing $missing")
    }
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
