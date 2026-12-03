val wsimport by configurations.creating
dependencies {
    compileOnly(project(":hr-ejb"))
    testImplementation(project(":hr-ejb"))
    wsimport("com.sun.xml.ws:jaxws-tools:4.0.3")
}

val contract = layout.projectDirectory.dir("src/main/webapp/WEB-INF/wsdl")
val soapSources = layout.buildDirectory.dir("generated/soap")
val generateSoap = tasks.register<JavaExec>("generateSoap") {
    inputs.dir(contract)
    outputs.dir(soapSources)
    classpath = wsimport
    mainClass.set("com.sun.tools.ws.WsImport")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(17)) })
    doFirst {
        val output = soapSources.get().asFile
        output.deleteRecursively()
        output.mkdirs()
        args("-Xnocompile", "-s", output, "-p", "lab.hr.soap.v1",
            "-wsdllocation", "WEB-INF/wsdl/hr-v1.wsdl", contract.file("hr-v1.wsdl").asFile)
    }
}
sourceSets.main { java.srcDir(soapSources) }
tasks.compileJava { dependsOn(generateSoap) }

tasks.war {
    archiveFileName.set("hr.war")
    classpath = files()
    // The old JAX-RS implementation is compiled for verifyOpenApi only.
    webInf {
        from(sourceSets.main.get().output) {
            into("classes")
            include("lab/hr/soap/**")
        }
    }
}
