dependencies { compileOnly(project(":hr-ejb")) }

tasks.war {
    archiveFileName.set("hr.war")
    classpath = files(sourceSets.main.get().output)
}
