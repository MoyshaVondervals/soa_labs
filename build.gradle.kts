import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
    base
    id("org.springframework.boot") version "2.7.18" apply false
}

val swaggerVersion = "2.2.55"
val specDir = layout.projectDirectory.dir("docs/openapi")
val codegenDir = layout.projectDirectory.dir("codegen")

configure(listOf(project(":worker-service"), project(":hr-service"), project(":hr-ejb"))) {
    apply(plugin = "java")
    if (name == "hr-service") apply(plugin = "war")
    if (name != "hr-service") apply(plugin = "org.openapi.generator")
    repositories { mavenCentral() }
    extensions.configure<JavaPluginExtension> { toolchain.languageVersion.set(JavaLanguageVersion.of(17)) }
    tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
    tasks.withType<Test>().configureEach { useJUnitPlatform() }

    val jakarta = name != "worker-service"
    val swaggerArtifact = if (jakarta) "-jakarta" else ""
    val openapiTool by configurations.creating
    dependencies {
        if (jakarta) "compileOnly"("jakarta.platform:jakarta.jakartaee-api:10.0.0")
        "implementation"("io.swagger.core.v3:swagger-annotations$swaggerArtifact:$swaggerVersion")
        "implementation"("com.fasterxml.jackson.core:jackson-databind:2.18.3")
        "implementation"("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:2.18.3")
        if (jakarta) "testImplementation"("jakarta.platform:jakarta.jakartaee-api:10.0.0")
        "testImplementation"("org.junit.jupiter:junit-jupiter:5.11.4")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
        openapiTool("io.swagger.core.v3:swagger-jaxrs2$swaggerArtifact:$swaggerVersion")
        if (jakarta) openapiTool("jakarta.platform:jakarta.jakartaee-api:10.0.0")
        else openapiTool("javax.ws.rs:javax.ws.rs-api:2.1.1")
    }

    if (name == "hr-service") return@configure

    val specName = if (name == "hr-ejb") "hr-service" else name
    val serviceName = specName.removeSuffix("-service")
    val basePackage = "lab.$serviceName"
    val applicationClass = "$basePackage.${serviceName.replaceFirstChar { it.uppercase() }}Application"
    val specFile = specDir.file("$specName.yaml")
    val codegenSpecDir = layout.buildDirectory.dir("openapi/codegen-spec")
    val generatedDir = layout.buildDirectory.dir("generated/openapi")

    val prepareOpenApiSpec = tasks.register("prepareOpenApiSpec") {
        inputs.dir(specDir)
        outputs.dir(codegenSpecDir)
        doLast {
            val target = codegenSpecDir.get().asFile
            target.deleteRecursively()
            target.mkdirs()
            specDir.asFile.listFiles { file -> file.extension == "yaml" }!!.forEach { it.copyTo(target.resolve(it.name)) }
            val pathKey = Regex("""^  (/[^/:]+)(/.*)?:\s*$""")
            val lines = specFile.asFile.readLines()
            if (lines.mapNotNull { pathKey.find(it)?.groupValues?.get(1) }.distinct().size != 1)
                throw GradleException("All paths in ${specFile.asFile.name} must share one base path")
            target.resolve(specFile.asFile.name).writeText(
                lines.joinToString("\n", postfix = "\n") { line ->
                    pathKey.find(line)?.let { "  " + it.groupValues[2].ifEmpty { "/" } + ":" } ?: line
                })
        }
    }

    tasks.named<GenerateTask>("openApiGenerate") {
        dependsOn(prepareOpenApiSpec)
        generatorName.set("lab-jaxrs")
        inputSpec.set(codegenSpecDir.map { it.file(specFile.asFile.name) })
        outputDir.set(generatedDir)
        templateDir.set(codegenDir.dir("templates"))
        apiPackage.set("$basePackage.api")
        modelPackage.set("$basePackage.api.model")
        modelNameSuffix.set("Dto")
        cleanupOutput.set(true)
        generateApiTests.set(false)
        generateModelTests.set(false)
        generateApiDocumentation.set(false)
        generateModelDocumentation.set(false)
        configOptions.set(mapOf(
            "sourceFolder" to "src/main/java",
            "interfaceOnly" to "true",
            "returnResponse" to "true",
            "useTags" to "true",
            "useJakartaEe" to jakarta.toString(),
            "useSwaggerV3Annotations" to "true",
            "useSwaggerAnnotations" to "false",
            "useBeanValidation" to "false",
            "openApiNullable" to "false",
            "dateLibrary" to "java8",
            "hideGenerationTimestamp" to "true",
            "disallowAdditionalPropertiesIfNotPresent" to "false",
        ))
    }

    extensions.configure<SourceSetContainer> {
        named("main") { java.srcDir(generatedDir.map { it.dir("src/main/java") }) }
    }
    tasks.named("compileJava") { dependsOn("openApiGenerate") }

    val launcher = extensions.getByType<JavaToolchainService>()
        .launcherFor { languageVersion.set(JavaLanguageVersion.of(17)) }
    val hrEjb = project.name == "hr-ejb"
    val mainSources = extensions.getByType<SourceSetContainer>()["main"]
    val verifyClasspath = provider {
        openapiTool + mainSources.output + mainSources.compileClasspath +
            if (hrEjb) project(":hr-service").extensions.getByType<SourceSetContainer>()["main"].output else files()
    }
    tasks.register<Exec>("verifyOpenApi") {
        group = "verification"
        description = "Builds the OpenAPI spec from compiled code and compares it with docs/openapi."
        dependsOn("classes")
        if (hrEjb) dependsOn(":hr-service:classes")
        val output = rootProject.layout.projectDirectory.file("docs/openapi-from-code/${specFile.asFile.name}")
        doFirst {
            val checker = layout.buildDirectory.file("openapi/OpenApiCheck.java").get().asFile
            checker.parentFile.mkdirs()
            checker.writeText(codegenDir.file("OpenApiCheck.java").asFile.readText().let { if (jakarta) it else it.replace("jakarta.ws.rs", "javax.ws.rs") })
            commandLine(
                launcher.get().executablePath.asFile.path, "-cp", verifyClasspath.get().asPath,
                layout.buildDirectory.file("openapi/OpenApiCheck.java").get().asFile.path,
                applicationClass, specFile.asFile.path, output.asFile.path)
        }
    }
}

val npmFile: File = run {
    val name = if (System.getProperty("os.name").startsWith("Windows")) "npm.cmd" else "npm"
    val path = System.getenv("PATH").orEmpty().split(File.pathSeparator)
    (path + listOf("/opt/homebrew/bin", "/usr/local/bin")).map { File(it, name) }.firstOrNull { it.canExecute() }
        ?: File(name)
}
val npm = npmFile.path
val npmPath = listOfNotNull(npmFile.parent, System.getenv("PATH")).joinToString(File.pathSeparator)

tasks.register<Exec>("frontendInstall") {
    workingDir("frontend")
    environment("PATH", npmPath)
    commandLine(npm, "ci", "--no-audit", "--no-fund")
    inputs.files("frontend/package.json", "frontend/package-lock.json")
    outputs.dir("frontend/node_modules")
}

tasks.register<Exec>("frontendBuild") {
    dependsOn("frontendInstall")
    workingDir("frontend")
    environment("PATH", npmPath)
    commandLine(npm, "run", "build")
    inputs.dir("frontend/src")
    inputs.dir("frontend/public")
    inputs.files("frontend/index.html", "frontend/tsconfig.json", "frontend/vite.config.ts")
    outputs.dir("frontend/dist")
}
