// upbox: plain JVM tests for the badge preference logic and the gesture engine.
// Run through scripts/test.sh; the project only compiles the Android-free
// model and gesture engine files in ../src.
plugins {
    kotlin("jvm") version "2.4.21"
}

repositories {
    mavenCentral()
    google()
}

dependencies {
    testImplementation(kotlin("test-junit"))
    // upbox: platform org.json is not available on the plain JVM; the fontsource
    // model parses API responses with it.
    implementation("org.json:json:20250517")
    // upbox: synthetic SQLite fixtures for the backup WAL folding test.
    testImplementation("org.xerial:sqlite-jdbc:3.41.2.2")
}

kotlin {
    jvmToolchain(21)
}

sourceSets {
    main {
        kotlin.srcDir("../src/app/upbox/badge/model")
        kotlin.srcDir("../src/app/upbox/gestures/engine")
        // Android-free drawer preference migration (DrawerSearchBarStore).
        kotlin.srcDir("../src/app/upbox/drawer/model")
        // Android-free Nova-style folder and badge styling model.
        kotlin.srcDir("../src/app/upbox/style/model")
        // Android-free Fontsource id mapping, API parsing and cache layout.
        kotlin.srcDir("../src/app/upbox/fonts/model")
        // Android-free backup format parsing, profile mapping and key remapping.
        kotlin.srcDir("../src/app/upbox/backup/model")
        // Android-free Google-free defaults, store link resolution and hiding policy.
        kotlin.srcDir("../src/app/upbox/nogoogle/model")
        // Android-free search settings, tag matching, unit/currency conversion and Nextcloud parsing.
        kotlin.srcDir("../src/app/upbox/search/model")
        // Android-free fallback icon settings, palette extraction, pixelation and monograms.
        kotlin.srcDir("../src/app/upbox/fallback/model")
        // Android-free automatic backup policy and settings JSON export/import.
        kotlin.srcDir("../src/app/upbox/data/model")
        // Android-free hidden-app privacy screen rules.
        kotlin.srcDir("../src/app/upbox/privacy/model")
        // Android-free bitweather snapshot parsing, text sizing and occupied-row migration.
        kotlin.srcDir("../src/app/upbox/weather/model")
        // Android-free webhook validation, action template resolution and swipe thresholds.
        kotlin.srcDir("../src/app/upbox/actions/model")
        // Android-free recents compatibility layouts, ProtoLog guard and recovery policy.
        kotlin.srcDir("../src/app/upbox/recents/model")
        // The motion adapter is the only engine file that touches android.view.MotionEvent.
        // It is covered by the emulator test pad instead of this plain JVM project.
        kotlin.exclude("**/MotionEventAdapter.kt")
        // upbox: the drawer layout and popup fit math is plain Java; Android hooks are not.
        java.srcDir("../src/app/upbox/drawer")
        java.srcDir("../src/app/upbox/popup/model")
        java.include("**/DrawerGeometry.java")
        java.include("**/PopupFit.java")
    }
}

tasks.test {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
    }
}
