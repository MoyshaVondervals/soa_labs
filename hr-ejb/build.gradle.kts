tasks.jar { archiveFileName.set("hr-ejb.jar") }

val wsimport by configurations.creating
dependencies {
    wsimport("com.sun.xml.ws:jaxws-tools:4.0.3")
    testRuntimeOnly("com.sun.xml.ws:jaxws-rt:4.0.3")
}
val bridgeContract = tasks.register<Sync>("prepareBridgeContract") {
    from(rootProject.file("mule-hr/src/main/resources/wsdl/worker-bridge-v1.wsdl"))
    from(rootProject.file("hr-service/src/main/webapp/WEB-INF/wsdl/hr-v1.xsd"))
    into(layout.buildDirectory.dir("bridge-contract"))
}
val bridgeSources = layout.buildDirectory.dir("generated/worker-bridge")
val generateBridgeClient = tasks.register<JavaExec>("generateBridgeClient") {
    inputs.files(bridgeContract)
    outputs.dir(bridgeSources)
    classpath = wsimport
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(17)) })
    mainClass.set("com.sun.tools.ws.WsImport")
    doFirst {
        val output = bridgeSources.get().asFile
        output.deleteRecursively()
        output.mkdirs()
        args("-Xnocompile", "-s", output, "-p", "lab.hr.bridge.v1",
             "-wsdllocation", "/wsdl/worker-bridge-v1.wsdl",
             bridgeContract.get().destinationDir.resolve("worker-bridge-v1.wsdl"))
    }
}
sourceSets.main { java.srcDir(bridgeSources) }
tasks.compileJava { dependsOn(generateBridgeClient) }
tasks.processResources { from(bridgeContract) { into("wsdl") } }
