pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Lirika"
// fakeplayer: alat tes saja (pemutar palsu + layar penghitung sentuhan), tidak ikut ke APK Lirika.
include(":app", ":fakeplayer")
