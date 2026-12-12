import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication

plugins {
    id("com.android.library") version "8.9.1" apply false
    id("com.android.application") version "8.9.1" apply false
    id("org.jetbrains.kotlin.android") version "2.1.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.20" apply false
}

allprojects {
    group = "in.namoid"
    version = "0.1.0-SNAPSHOT"
}

subprojects {
    plugins.withId("maven-publish") {
        extensions.configure<PublishingExtension> {
            repositories {
                maven {
                    name = "Local"
                    url = rootProject.layout.buildDirectory.dir("maven-repository").get().asFile.toURI()
                }
            }
            publications.withType<MavenPublication>().configureEach {
                pom {
                    name.set(if (project.name == "ui") "NamoID Android Compose UI" else "NamoID Android SDK")
                    description.set("Unpublished development SDK for NamoID native Android authentication")
                    url.set("https://github.com/namoidhq/namoid-android")
                    licenses {
                        license {
                            name.set("MIT License")
                            url.set("https://opensource.org/license/mit")
                        }
                    }
                    developers {
                        developer {
                            id.set("namoidhq")
                            name.set("PolyMindsLabs Pvt. Ltd.")
                        }
                    }
                    scm {
                        url.set("https://github.com/namoidhq/namoid-android")
                        connection.set("scm:git:https://github.com/namoidhq/namoid-android.git")
                    }
                }
            }
        }
    }
}
