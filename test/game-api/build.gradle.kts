plugins { `java-library` }

repositories { mavenCentral() }

dependencies {
    implementation(project(":core"))
    compileOnly("org.slf4j:slf4j-api:2.0.9")
    compileOnly("com.google.code.gson:gson:2.10.1")

    testImplementation(platform("org.junit:junit-bom:5.10.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("com.google.code.gson:gson:2.10.1")
    testRuntimeOnly("org.slf4j:slf4j-nop:2.0.9")
}

java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
tasks.withType<JavaCompile>().configureEach { options.release = 21; options.encoding = "UTF-8" }

tasks.test {
    useJUnitPlatform()
    workingDir = layout.buildDirectory.dir("test-work").get().asFile.also { it.mkdirs() }
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
