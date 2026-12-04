// 聚合根：不套 GTNH 约定插件，只做传话。
// 各家独立版本、独立构建：改哪家跑哪家。

tasks.register("buildAll") {
    group = "aggregation"
    description = "Build both kernel and mcp."
    dependsOn(gradle.includedBuild("gtnh_shell_kernel").task(":build"))
    dependsOn(gradle.includedBuild("gtnh_shell_mcp").task(":build"))
}

tasks.register("buildKernel") {
    group = "aggregation"
    description = "Build kernel only."
    dependsOn(gradle.includedBuild("gtnh_shell_kernel").task(":build"))
}

tasks.register("buildMcp") {
    group = "aggregation"
    description = "Build mcp bridge only."
    dependsOn(gradle.includedBuild("gtnh_shell_mcp").task(":build"))
}

tasks.register("testAll") {
    group = "aggregation"
    description = "Test both kernel and mcp."
    dependsOn(gradle.includedBuild("gtnh_shell_kernel").task(":test"))
    dependsOn(gradle.includedBuild("gtnh_shell_mcp").task(":test"))
}
