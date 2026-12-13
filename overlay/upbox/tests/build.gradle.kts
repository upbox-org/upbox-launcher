// upbox: plain JVM tests for the badge preference logic.
// Run through scripts/test.sh; the project only compiles the Android-free
// model files in ../src/app/upbox/badge/model.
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
    }
}

tasks.test {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
    }
}
