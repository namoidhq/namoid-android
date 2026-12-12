import org.gradle.api.publish.maven.MavenPublication

plugins { id("maven-publish"); id("com.android.library"); id("org.jetbrains.kotlin.android") }
android {
    publishing {
        singleVariant("release") { withSourcesJar() }
    }

    namespace = "in.namoid.android"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.android.play:integrity:1.6.0")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    api("androidx.browser:browser:1.10.0")
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["release"])
                artifactId = "android"
            }
        }
    }
}
