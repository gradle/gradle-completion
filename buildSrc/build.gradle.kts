plugins {
    `kotlin-dsl`
    alias(libs.plugins.detekt)
}

repositories {
    mavenCentral()
    gradlePluginPortal()
}

dependencies {
    implementation(libs.gson)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.mokk)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    inputs.file(layout.settingsDirectory.file("../gradle-completion.bash.template"))
        .withPropertyName("bashTemplate")
        .withPathSensitivity(PathSensitivity.NONE)
    inputs.file(layout.settingsDirectory.file("../gradle-completion.bash"))
        .withPropertyName("bashScript")
        .withPathSensitivity(PathSensitivity.NONE)
    inputs.file(layout.settingsDirectory.file("../_gradle.template"))
        .withPropertyName("zshTemplate")
        .withPathSensitivity(PathSensitivity.NONE)
    inputs.file(layout.settingsDirectory.file("../_gradle"))
        .withPropertyName("zshScript")
        .withPathSensitivity(PathSensitivity.NONE)
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
}

tasks.validatePlugins {
    enableStricterValidation = true
}

detekt {
    buildUponDefaultConfig = true
    config.from(layout.settingsDirectory.file("../gradle/detekt.yml"))
}
