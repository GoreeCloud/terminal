// SPDX-License-Identifier: Apache-2.0
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
val pins = rootProject.file("engines/versions.txt").readLines().filter { it.matches(Regex("[A-Z_]+=.*")) }.associate { it.substringBefore("=") to it.substringAfter("=") }
android {
    namespace = "com.goreecloud.terminal"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    ndkVersion = pins.getValue("NDK")
    defaultConfig {
        // GoreeCloud Terminal Remote. It keeps the name that Android knows it by since the first preview, so that an update keeps its computers and its key.
        applicationId = "com.goreecloud.terminal"
        minSdk = pins.getValue("API").toInt()
        targetSdk = 37
        versionCode = 5
        versionName = "0.1.0-dev.5"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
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
            jniLibs.directories.add(layout.buildDirectory.dir("programs").get().asFile.path)
        }
    }
    // Android only runs programs that lie unpacked beside the app's libraries.
    packaging { jniLibs { useLegacyPackaging = true } }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    lint { warningsAsErrors = true; disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi") }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// The ssh program travels under the name of a library, because that is the only kind of program that Android unpacks.
val programs by tasks.registering(Copy::class) {
    for (abi in listOf("arm64-v8a", "x86_64")) from(rootProject.file("engines/out/$abi/ssh")) { into(abi); rename { "libssh_client.so" } }
    into(layout.buildDirectory.dir("programs"))
}
tasks.named("preBuild") { dependsOn(programs) }

dependencies {
    implementation("androidx.activity:activity-compose:1.12.3")
    implementation("androidx.compose.ui:ui:1.13.0")
    implementation("androidx.compose.foundation:foundation:1.13.0")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("com.google.zxing:core:3.5.4")
    implementation("org.snakeyaml:snakeyaml-engine:3.2")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
