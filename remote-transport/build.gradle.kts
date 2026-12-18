plugins {
    alias(libs.plugins.kotlin.jvm)
}
kotlin { jvmToolchain(17) }
dependencies {
    api(project(":protocol"))
    api(libs.kotlinx.coroutines.core)
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    testImplementation(libs.junit)
}
tasks.withType<Test>().configureEach { useJUnit() }
