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
    moduleName.set("photoforge-ui")
    dokkaSourceSets.configureEach {
        // "Source" links in the docs point at this file on GitHub.
        sourceLink {
            localDirectory.set(file("src/main/java"))
            remoteUrl("https://github.com/Muzamilabdallah/photoEditor/tree/master/photoeditor-ui-default/src/main/java")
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
        include("io.github.photoforge.ui.**")
    }
}

android {
    namespace = "io.github.photoforge.uidefault"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        minSdk = 24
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
    }

}

// Central artifact: io.github.photoforge:photoforge-ui. JitPack keeps the
// pre-rename artifact name so its existing coordinates still resolve.
val artifactId = if (System.getenv("JITPACK") == "true") "photoeditor-ui-default" else "photoforge-ui"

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
        name = "PhotoForge UI"
        description = "Default UI for PhotoForge: tool panels, bottom nav, and token-based theme over photoforge-core."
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

    // `api` so Mode B consumers get core's types (PhotoEditorState,
    // EditorShape, ShapeToolState, …) transitively from this one artifact.
    // The generated POM declares photoeditor-core as a compile dependency.
    api(project(":photoeditor-core"))

    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.material3)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.ui.unit)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    // Screenshot tests (Roborazzi over Robolectric native graphics).
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
