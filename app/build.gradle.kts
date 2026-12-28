plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.kotlin)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

android {
    namespace = "com.tide.watch"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.tide.watch"
        minSdk = 26
        targetSdk = 35
        versionCode = 51
        versionName = "0.5.3-r7.5.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all {
        it.useJUnitPlatform()
        it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    }
}
dependencies {
    implementation(platform(libs.bom))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-ripple")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-util")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation(libs.activity)
    implementation(libs.navigation)
    implementation(libs.room)
    implementation(libs.datastore)
    implementation(libs.hilt)
    ksp(libs.roomCompiler)
    ksp(libs.hiltCompiler)
    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation(platform(libs.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine:5.11.4")
    testRuntimeOnly(libs.launcher)
    androidTestImplementation(platform(libs.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
detekt { config.setFrom(rootProject.file("detekt.yml")) }

// Lumo generates upstream source with its own formatting and naming conventions.
ktlint { filter { exclude("**/ui/lumo/**") } }
tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    exclude("**/ui/lumo/**")
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

val verifyKnowledgeBudget by tasks.registering {
    val source = layout.projectDirectory.dir("src/main/resources/tide")
    inputs.dir(source)
    doLast {
        val files = source.asFileTree.files
        val topics = source.file("topics.tsv").asFile
        val industries = source.file("industries.tsv").asFile
        check(files == setOf(topics, industries)) { "Only the two text catalogs may ship in tide/" }
        val bytes = files.sumOf { it.length() }
        check(bytes <= 768 * 1024L && topics.length() <= 256 * 1024L) {
            "Knowledge budget exceeded: $bytes bytes. Split optional topics into separate TSV packs."
        }
        check(topics.useLines { it.count() } <= 2048) { "Too many bundled topics" }
        logger.lifecycle("TIDE offline catalog: $bytes / 786432 bytes")
    }
}
tasks.named("preBuild") { dependsOn(verifyKnowledgeBudget) }
