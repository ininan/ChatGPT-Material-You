pluginManagement {
    repositories {
        // Maven Central 对 Actions 出口 IP 频繁 429，走 Google 的 Central 镜像
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "centralMirror"
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "centralMirror"
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "md3valdi"
include(":app")
