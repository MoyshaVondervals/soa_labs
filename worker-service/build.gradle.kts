apply(from = rootProject.file("gradle/cloud.gradle"))

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-jersey")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.cloud:spring-cloud-starter-config")
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-client")
    runtimeOnly("org.postgresql:postgresql:42.7.5")
    testRuntimeOnly("org.glassfish:javax.el:3.0.1-b12")
}

tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    archiveFileName.set("worker.jar")
    dependsOn(rootProject.tasks.named("frontendBuild"))
    from(rootProject.file("frontend/dist")) { into("BOOT-INF/classes/static") }
    from(rootProject.file("docs/openapi")) {
        into("BOOT-INF/classes/static/docs")

    }
}
