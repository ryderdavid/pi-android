plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // `api`, not `implementation`: PiResponses/PiLaunchOptions/PiEvent expose
    // JsonObject and JsonElement, so kotlinx-serialization is part of this
    // module's public surface. With `implementation` the :app module compiles
    // against types it cannot name.
    api(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    // A2UI v1.0 messages, data model and functions (app.pi.protocol.a2ui). `api`: the
    // session fold hands its RendererState and parsed messages to :app's renderer.
    api(libs.a2ui.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.core)
}

tasks.withType<Test>().configureEach {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
