plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// 开发期自测：-PtestWorld=存档名 时自动进入该世界（共测自动进世界用）。
tasks.withType<JavaExec>().configureEach {
    if (name == "runClient17") {
        providers.gradleProperty("testWorld").orNull?.let { systemProperty("gtnhshell.testWorld", it) }
        providers.gradleProperty("testProbe").orNull?.let { systemProperty("gtnhshell.queryProbe", it) }
        providers.gradleProperty("testCase").orNull?.let { systemProperty("gtnhshell.gametest", it) }
        providers.gradleProperty("testCatalyst").orNull?.let { systemProperty("gtnhshell.catalystProbe", it) }
        providers.gradleProperty("testSlotProbe").orNull?.let { systemProperty("gtnhshell.slotProbe", it) }
    }
}
