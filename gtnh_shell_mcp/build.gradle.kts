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
    }
}
