apply(from = rootProject.file("gradle/cloud.gradle"))

dependencies {
    "implementation"("org.springframework.cloud:spring-cloud-starter-netflix-eureka-server")
    "implementation"("org.springframework.cloud:spring-cloud-starter-config")
}
