// Paper 플러그인 어댑터 — Paper(Bukkit API)의 서버 포트를 고정 초대 코드의 QUIC 터널로 열어 준다. 마인크래프트·Fabric 에 의존하지 않고 코어(:core)를 그대로 쓴다.
// 한 jar 에 코어와 QUIC(kwik) 를 번들한다 — Paper 는 slf4j·gson·adventure 를 이미 가졌으므로 compileOnly.
// 코어가 Java 21 바이트코드라 Java 21 이상에서 돌려야 한다(Paper 1.21+ 는 모두 해당).
plugins {
    `java-library`
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    implementation(project(":core"))
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly("org.slf4j:slf4j-api:2.0.9")
    compileOnly("com.google.code.gson:gson:2.10.1")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
}

// 플러그인 버전 = 모드 버전(stonecutter.properties.toml 의 mod.version)
val pluginVersion = Regex("""mod\.version\s*=\s*"([^"]+)"""").find(rootProject.file("stonecutter.properties.toml").readText())?.groupValues?.get(1) ?: "dev"

tasks.processResources {
    inputs.property("version", pluginVersion)
    filesMatching("plugin.yml") { expand("version" to pluginVersion) }
}

tasks.jar {
    archiveBaseName.set("instant-p2p-paper")
    // NMS 를 안 쓰는 Bukkit API 플러그인이다 — 서버가 스피곳 매핑으로 보고 jar 를 다시 변환하지 않게 알린다
    manifest { attributes("paperweight-mappings-namespace" to "mojang") }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    dependsOn(project(":core").tasks.named("jar"))
    // 코어 + kwik(그 런타임 의존) 번들 — 클라이언트 jar 와 같은 방식. 코어 먼저(패치한 kwik 클래스가 원본보다 앞서야 한다).
    from({
        configurations.runtimeClasspath.get().filter { it.name.endsWith(".jar") }.map { zipTree(it) }
    })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF", "module-info.class")
}

// 배포 폴더(versions/all)에 버전을 붙여 모은다 — 루트 build 가 이 프로젝트의 build 도 돌리므로 릴리스 때 자동으로 생긴다.
val publishJar = tasks.register<Copy>("publishJar") {
    from(tasks.jar)
    into(rootProject.file("versions/all"))
    rename { "instant-p2p-paper-$pluginVersion.jar" }
}
tasks.build { finalizedBy(publishJar) }
