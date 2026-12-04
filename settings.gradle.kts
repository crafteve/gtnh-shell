pluginManagement {
    repositories {
        maven {
            name = "GTNH Maven"
            url = uri("https://nexus.gtnewhorizons.com/repository/public/")
            mavenContent {
                includeGroup("com.gtnewhorizons")
                includeGroupByRegex("com\\.gtnewhorizons\\..+")
            }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

// 根只做聚合，不套 gtnhsettingsconvention（它要求 modName，根不是模组）。
rootProject.name = "gtnh-shell"

includeBuild("gtnh_shell_kernel")
includeBuild("gtnh_shell_mcp")
