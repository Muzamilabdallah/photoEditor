import com.vanniktech.maven.publish.AndroidSingleVariantLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.maven.publish)
    alias(libs.plugins.dokka)
    // Screenshot tests: record with `recordRoborazziDebug`, CI runs
    // `verifyRoborazziDebug`. Reference images live in src/test/screenshots.
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.baselineprofile)
}

// Project-level coordinates (not just publication-level) so the POM that
// ui-default generates references core with the right group and version.
// Both come from gradle.properties. JitPack builds keep the old
// com.github.Muzamilabdallah group so existing JitPack users can still
// resolve this release; it sets JITPACK=true in its build environment.
group = if (System.getenv("JITPACK") == "true") "com.github.Muzamilabdallah"
        else providers.gradleProperty("GROUP").get()
version = providers.gradleProperty("VERSION_NAME").get()

kotlin {
    // Every public declaration must say so: nothing becomes public API by
    // accident. Pairs with the binary-compatibility check (apiCheck).
    explicitApi()
}

dokka {
    moduleName.set("photoforge-core")
    dokkaSourceSets.configureEach {
        // "Source" links in the docs point at this file on GitHub.
        sourceLink {
            localDirectory.set(file("src/main/java"))
            remoteUrl("https://github.com/Muzamilabdallah/photoEditor/tree/master/photoeditor-core/src/main/java")
            remoteLineSuffix.set("#L")
        }
    }
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

// Roborazzi's jars are built with a newer Kotlin than this project's 2.0
// compiler reads by default. Only the unit-test compilation needs to read
// them, so relax the check there — library code is compiled normally.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    if (name.contains("UnitTest")) {
        compilerOptions.freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

baselineProfile {
    // Keep only this library's classes from the profile recorded on the
    // demo app (see :baselineprofile); it ships inside the AAR.
    filter {
        include("io.github.photoforge.**")
        exclude("io.github.photoforge.ui.**")
    }
}

android {
    // Distinct from `:app` and `:photoeditor-ui-default` namespaces so AGP
    // doesn't merge R classes. Kotlin source still lives under
    // io.github.photoforge.* for a clean public API surface.
    namespace = "io.github.photoforge.core"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // The on-device test app; without it, new Android versions show an
        // "built for an older version" dialog over the test screen.
        targetSdk = 36
    }

}

// Central artifact: io.github.photoforge:photoforge-core. JitPack keeps the
// pre-rename artifact name so its existing coordinates still resolve.
val artifactId = if (System.getenv("JITPACK") == "true") "photoeditor-core" else "photoforge-core"

mavenPublishing {
    coordinates(project.group.toString(), artifactId, project.version.toString())
    configure(
        AndroidSingleVariantLibrary(
            // The Dokka HTML docs, so javadoc.io and IDEs can show them.
            javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationHtml"),
            sourcesJar = SourcesJar.Sources(),
            variant = "release",
        )
    )
    publishToMavenCentral()
    // Sign only when a key is configured (the release workflow), so local,
    // CI and JitPack builds can still publishToMavenLocal without one.
    if (providers.gradleProperty("signingInMemoryKey").isPresent) {
        signAllPublications()
    }
    pom {
        name = "PhotoForge Core"
        description = "UI-agnostic photo editor engine for Jetpack Compose: editing canvas, element model, undo/redo, state holder, export."
        inceptionYear = "2026"
        url = "https://github.com/Muzamilabdallah/photoEditor"
        licenses {
            license {
                name = "The Apache License, Version 2.0"
                url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                distribution = "repo"
            }
        }
        developers {
            developer {
                id = "Muzamilabdallah"
                name = "Muzamilabdallah"
                url = "https://github.com/Muzamilabdallah"
            }
        }
        scm {
            url = "https://github.com/Muzamilabdallah/photoEditor"
            connection = "scm:git:https://github.com/Muzamilabdallah/photoEditor.git"
            developerConnection = "scm:git:ssh://git@github.com/Muzamilabdallah/photoEditor.git"
        }
    }
}

dependencies {
    baselineProfile(project(":baselineprofile"))

    // Re-exported so consumers don't have to add Compose dependencies
    // themselves. Deliberately NO material3 here: core is UI-toolkit-agnostic
    // (canvas + engine + state only) — panels and theming live in
    // :photoeditor-ui-default.
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    api(libs.androidx.compose.foundation)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.compose.ui.unit)

    testImplementation(libs.junit)
    // Screenshot tests (Roborazzi over Robolectric native graphics).
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // Exporter pixel tests run renderEdits on the JVM with Robolectric's
    // native graphics (real Skia), so they check actual drawn pixels.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)

    // On-device checks for what Robolectric can't do (hardware bitmaps).
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // TalkBack reachability checks read the real accessibility tree.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    // Compose's test library pulls an Espresso too old for API 36+.
    androidTestImplementation(libs.androidx.espresso.core)
}
