pluginManagement {
    repositories {
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        exclusiveContent {
            forRepository {
                ivy {
                    url = uri("https://github.com/GoreeCloud/gc-ui/releases/download")
                    patternLayout { artifact("v[revision]/[artifact]-[revision](-[classifier]).[ext]") }
                    metadataSources { gradleMetadata() }
                }
            }
            filter { includeModule("com.goreecloud.ui", "gc-ui-compose") }
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "GoreeCloudGallery"
include(":app")
