pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    // El plugin de Kotlin para la web agrega repositorios a cada módulo: se ignoran y se usan los de acá.
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
        // Herramientas con las que se compila y se prueba la web.
        toolRepository("https://nodejs.org/dist", "org.nodejs", "v[revision]/[artifact](-v[revision]-[classifier]).[ext]")
        toolRepository("https://github.com/yarnpkg/yarn/releases/download", "com.yarnpkg", "v[revision]/[artifact](-v[revision]).[ext]")
        toolRepository(
            "https://github.com/WebAssembly/binaryen/releases/download",
            "com.github.webassembly",
            "version_[revision]/[module]-version_[revision]-[classifier].[ext]",
        )
    }
}

fun RepositoryHandler.toolRepository(url: String, group: String, pattern: String) = exclusiveContent {
    forRepository {
        ivy(url) {
            patternLayout { artifact(pattern) }
            metadataSources { artifact() }
        }
    }
    filter { includeGroup(group) }
}

rootProject.name = "BatallaNaval"
include(":app", ":web", ":ui", ":shared", ":engine")
