// SPDX-License-Identifier: Apache-2.0
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Which processor GoreeCloud Terminal is built for: gradle -Pabi=x86_64 makes the one for emulators.
val abi = providers.gradleProperty("abi").getOrElse("arm64-v8a")
val pins = rootProject.file("engines/versions.txt").readLines().filter { it.matches(Regex("[A-Z_]+=.*")) }.associate { it.substringBefore("=") to it.substringAfter("=") }
android {
    namespace = "com.goreecloud.terminal"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    ndkVersion = pins.getValue("NDK")
    defaultConfig {
        minSdk = pins.getValue("API").toInt()
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Two apps that share the terminal itself, and nothing else. Each has its own code, permissions, programs and data.
    flavorDimensions += "app"
    productFlavors {
        // GoreeCloud Terminal Remote, for other computers. It keeps the name that Android knows it by since the first preview, so that an update keeps its computers and its key.
        create("remote") { dimension = "app"; applicationId = "com.goreecloud.terminal"; versionCode = 7; versionName = "0.1.0-dev.7"; ndk { abiFilters += listOf("arm64-v8a", "x86_64") } }
        // GoreeCloud Terminal, for the phone itself. It brings a whole Debian along, so each package is for one processor.
        create("local") { dimension = "app"; applicationId = "com.goreecloud.terminal.local"; versionCode = 1; versionName = "0.1.0-dev.1"; ndk { abiFilters += abi } }
    }
    buildTypes {
        debug { applicationIdSuffix = ".proof" }
        release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }
    }
    // The app that a person can install before it has a signing key of its own. It lives beside the final one later.
    buildTypes { create("preview") { initWith(getByName("release")); applicationIdSuffix = ".preview"; matchingFallbacks += "release" } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    sourceSets {
        getByName("main") {
            kotlin.directories.add(rootProject.file("core/out").path)
            jniLibs.directories.add(rootProject.file("core/out/jniLibs").path)
        }
        getByName("remote") { jniLibs.directories.add(layout.buildDirectory.dir("programs").get().asFile.path) }
        getByName("local") { jniLibs.directories.add(layout.buildDirectory.dir("helper").get().asFile.path); assets.directories.add(layout.buildDirectory.dir("debian").get().asFile.path) }
    }
    androidResources { noCompress += "xz" }
    // Android only runs programs that lie unpacked beside the app's libraries.
    packaging { jniLibs { useLegacyPackaging = true } }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    // Terminal comes in one package for each processor, because each has its own Debian. So no package is without one by mistake.
    lint { warningsAsErrors = true; disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi", "ChromeOsAbiSupport") }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// The ssh program travels under the name of a library, because that is the only kind of program that Android unpacks.
val programs by tasks.registering(Copy::class) {
    for (abi in listOf("arm64-v8a", "x86_64")) from(rootProject.file("engines/out/$abi/ssh")) { into(abi); rename { "libssh_client.so" } }
    into(layout.buildDirectory.dir("programs"))
}
tasks.matching { it.name.startsWith("preRemote") }.configureEach { dependsOn(programs) }
// The same for the helper that gives Debian its own root. Debian itself is only text and data until the app has unpacked it.
val helper by tasks.registering(Sync::class) { from(rootProject.file("engines/out-local/$abi")) { include("proot", "loader"); into(abi); rename { "lib$it.so" } }; into(layout.buildDirectory.dir("helper")) }
val debian by tasks.registering(Sync::class) { from(rootProject.file("engines/out-local/$abi")) { include("debian.tar.xz") }; into(layout.buildDirectory.dir("debian")) }
tasks.matching { it.name.startsWith("preLocal") }.configureEach { dependsOn(helper, debian) }

dependencies {
    implementation("androidx.activity:activity-compose:1.12.3")
    implementation("androidx.compose.ui:ui:1.13.0")
    implementation("androidx.compose.foundation:foundation:1.13.0")
    "remoteImplementation"("androidx.camera:camera-camera2:1.7.0")
    "remoteImplementation"("androidx.camera:camera-lifecycle:1.7.0")
    "remoteImplementation"("androidx.camera:camera-view:1.7.0")
    "remoteImplementation"("com.google.zxing:core:3.5.4")
    "remoteImplementation"("org.snakeyaml:snakeyaml-engine:3.2")
    "localImplementation"("org.tukaani:xz:1.10")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
