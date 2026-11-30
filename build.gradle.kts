// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.maven.publish) apply false
    // Public API baseline: api/*.api in each library; `apiCheck` (part of
    // `check`, and run in CI) fails on any unrecorded API change. After an
    // intended change, run `./gradlew apiDump` and commit the diff.
    alias(libs.plugins.binary.compatibility)
    // API reference site: `./gradlew :dokkaGenerate` → build/dokka/html,
    // both libraries in one site. Published to GitHub Pages by docs.yml.
    alias(libs.plugins.dokka)
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
}

apiValidation {
    // The demo app isn't published.
    ignoredProjects += listOf("app", "baselineprofile")
}

dependencies {
    dokka(project(":photoeditor-core"))
    dokka(project(":photoeditor-ui-default"))
}

dokka {
    moduleName.set("PhotoForge")
}
