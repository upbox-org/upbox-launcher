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
        // The motion adapter is the only engine file that touches android.view.MotionEvent.
        // It is covered by the emulator test pad instead of this plain JVM project.
        kotlin.exclude("**/MotionEventAdapter.kt")
        // upbox: the drawer layout math is plain Java; the Android hooks next to it are not.
        java.srcDir("../src/app/upbox/drawer")
        java.include("**/DrawerGeometry.java")
    }
}

tasks.test {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
    }
}
