plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.goreecloud.gallery"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.goreecloud.gallery"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-dev"
        // Shown on the About page. Hosted builds pass the exact commit and its date.
        buildConfigField("String", "REVISION", "\"" + (System.getenv("GC_REVISION") ?: "local").take(12) + "\"")
        buildConfigField("String", "BUILD_DATE", "\"" + (System.getenv("GC_BUILD_DATE") ?: "local build").take(12) + "\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes {
        // It has no signature on purpose, so it can't be installed until a release key is approved.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    // Leaves out the encrypted dependency list that only Google can read.
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    sourceSets["main"].assets.directories.add(layout.buildDirectory.dir("license").get().asFile.path)
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// The license page inside the app is the same file as in the repository.
val copyLicense = tasks.register<Copy>("copyLicense") {
    from(rootProject.file("LICENSE")) { rename { "LICENSE.txt" } }
    into(layout.buildDirectory.dir("license"))
}
tasks.named("preBuild") { dependsOn(copyLicense) }

dependencies {
    implementation("com.goreecloud.ui:gc-ui-compose:1.3.0")
    implementation("androidx.activity:activity-compose:1.12.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-ui-compose:1.11.2")
    // Only the parts that read files on this phone. The network parts stay out.
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-gif:3.7.0")
    constraints {
        implementation("com.google.guava:guava:33.8.0-android") { because("Media3 brings a version with GHSA-xxph-c9ww-hj94") }
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
