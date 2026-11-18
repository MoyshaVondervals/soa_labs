plugins { ear }

repositories { mavenCentral() }

dependencies {
    deploy(project(path = ":hr-ejb", configuration = "archives"))
    deploy(project(path = ":hr-service", configuration = "archives"))
    earlib("com.fasterxml.jackson.core:jackson-databind:2.18.3")
    earlib("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:2.18.3")
    earlib("io.swagger.core.v3:swagger-annotations-jakarta:2.2.55")
}

tasks.ear {
    archiveFileName.set("hr.ear")
    deploymentDescriptor {
        applicationName = "hr"
        module("hr-ejb.jar", "ejb")
        webModule("hr.war", "/")
        libraryDirectory = "lib"
    }
}
