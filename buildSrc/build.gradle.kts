plugins { java }

repositories {
    gradlePluginPortal()
    mavenCentral()
}

dependencies {
    implementation("org.openapitools:openapi-generator-gradle-plugin:7.26.0")
    implementation("org.openapitools:openapi-generator:7.26.0")
}
