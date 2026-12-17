plugins { id("com.android.application") }
android {
    namespace = "com.example.financebuddy"
    compileSdk { version = release(36) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.example.financebuddy"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "com.example.financebuddy.FinanceTestRunner"
        javaCompileOptions { annotationProcessorOptions { arguments["room.schemaLocation"] = "$projectDir/schemas" } }
    }
    buildTypes { release { optimization { enable = false } } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures { viewBinding = true }
    // Exported Room schemas are packaged into the test APK so MigrationTestHelper can build old versions.
    sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")
}
// Room writes the new schema JSON while compiling; make sure that happens before the test APK packages
// the schemas, otherwise MigrationTestHelper cannot find the newest version right after a version bump.
tasks.matching { it.name == "mergeDebugAndroidTestAssets" }.configureEach { dependsOn("compileDebugJavaWithJavac") }
dependencies {
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.13.0")
    implementation("androidx.lifecycle:lifecycle-livedata:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.11.0")
    implementation("androidx.navigation:navigation-fragment:2.10.1")
    implementation("androidx.navigation:navigation-ui:2.10.1")
    implementation("androidx.room:room-runtime:2.8.5")
    annotationProcessor("androidx.room:room-compiler:2.8.5")
    implementation("androidx.work:work-runtime:2.9.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-accessibility:3.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.room:room-testing:2.8.5")
    constraints {
        // room-testing reads exported schemas with kotlinx-serialization 1.8.x, but AGP pins test
        // libraries to the app's version (1.7.3 via room-runtime) → AbstractMethodError at runtime.
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1") {
            because("Keep app and androidTest on the same serialization version required by room-testing")
        }
    }
}

