// NeoForge 노드 전용 빌드스크립트 — settings.gradle.kts 의 vers("<버전>-neoforge", "<버전>").buildscript() 로 지정됨.
// Fabric 노드(build-26x.gradle.kts)와 같은 src/ 를 쓴다. 다른 점:
//   · NeoForge 는 클라이언트·서버가 한 소스 세트 — src/client 와 src/main 을 main 하나로 합쳐 컴파일한다(클라이언트 클래스는 서버에서 로드되지 않게 진입점이 가른다)
//   · Fabric API 를 부르는 코드는 src/neoforge/java 의 같은 이름(net.fabricmc.*) 호환 클래스가 받아 NeoForge 이벤트로 잇는다
//   · fabric.mod.json·Fabric 진입점은 빼고 META-INF/neoforge.mods.toml 을 쓴다
// 26.x 는 난독화가 없어(Mojang 이름) Fabric 노드와 같은 소스·같은 이름으로 컴파일된다.
plugins {
    id("net.neoforged.moddev") version "2.0.149"
    id("java-library")
}

evaluationDependsOn(":core")

// 1.21.x 는 소스가 Yarn 이름이라 이 노드에서 컴파일하지 않는다 — NeoForge 쪽(src/neoforge, Mojang 이름)만 컴파일하고, 공유 코드는 Fabric 노드의 배포 jar 를
// 병합할 때 Mojang 이름으로 옮겨 얹는다(tools/NeoRemap.java). 26.x 는 둘 다 Mojang 이름이라 이 노드가 공유 코드까지 컴파일한다.
val legacy = !stonecutter.current.version.startsWith("26.")

version = property("mod.version") as String
group = property("mod.group") as String
base.archivesName = "instant-p2p-neoforge-${stonecutter.current.version}"

repositories {
    mavenCentral()
    maven("https://maven.neoforged.net/releases")
}

// 소스 세트 — main(공통·서버) / neoforge(Fabric API 호환 계층·진입점, main 이 이걸 쓴다) / client(클라이언트, main·neoforge 를 쓴다). Stonecutter 는 소스 세트 이름으로 src/<이름> 을 처리한다.
val neoforge: SourceSet by sourceSets.creating
val client: SourceSet by sourceSets.creating
// 통합 jar 의 Fabric 전용 진입점(merged)은 이 노드에서 뺀다(통합 포장은 tools/MergeJars.java 가 따로 한다)
sourceSets.main {
    resources.srcDir(rootProject.file("resources")) // 공용 리소스(언어·텍스처·약관·릴리스 노트)는 src/ 밖
    if (legacy) java.exclude("**") else java.exclude("kfc/udp/merged/**")
    compileClasspath += neoforge.output
    runtimeClasspath += neoforge.output
}
client.apply {
    if (legacy) java.exclude("**") else java.exclude("kfc/udp/merged/**")
    compileClasspath += sourceSets.main.get().output + neoforge.output + sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().output + neoforge.output + sourceSets.main.get().runtimeClasspath
}

neoForge {
    version = sc.properties["deps.neoforge"] as String

    // 개발 실행 — Fabric 노드와 같은 -P 옵션(devName, quickPlay, runDir, vmArgs, signaling)
    runs {
        create("client") {
            client()
            gameDirectory = layout.projectDirectory.dir((findProperty("runDir") ?: "run").toString())
            programArguments.addAll("--username", (findProperty("devName") ?: "KITE2459Player").toString())
            findProperty("quickPlay")?.let { n -> programArguments.addAll("--quickPlaySingleplayer", n.toString()) }
            findProperty("quickPlayMp")?.let { a -> programArguments.addAll("--quickPlayMultiplayer", a.toString()) }
            findProperty("signaling")?.let { n -> jvmArguments.add("-Dkfcudp.signaling=$n") }
            findProperty("vmArgs")?.let { a -> jvmArguments.addAll(a.toString().split(" ").filter { it.isNotBlank() }) }
        }
        create("server") {
            server()
            gameDirectory = layout.projectDirectory.dir((findProperty("serverDir") ?: "run-server").toString())
            programArguments.add("--nogui")
            findProperty("signaling")?.let { n -> jvmArguments.add("-Dkfcudp.signaling=$n") }
            findProperty("serverVmArgs")?.let { a -> jvmArguments.addAll(a.toString().split(" ").filter { it.isNotBlank() }) }
        }
    }

    mods {
        create("instant_p2p") {
            sourceSet(sourceSets.main.get())
            sourceSet(neoforge)
            sourceSet(client)
        }
    }
}

// 모딩 의존성(NeoForge·마인크래프트)을 추가 소스 세트에도 건다
neoForge.addModdingDependenciesTo(neoforge)
neoForge.addModdingDependenciesTo(client)

dependencies {
    // 코어 — QUIC 터널·ICE·TURN·시그널링 전송(순수 Java). kwik 은 코어의 api 의존이라 같이 따라온다.
    implementation(project(":core"))
    "neoforgeImplementation"(project(":core"))
    "clientImplementation"(project(":core"))
}

tasks.processResources {
    exclude("fabric.mod.json") // Fabric 설명 파일은 이 jar 에 넣지 않는다
}
// 설명 파일(neoforge.mods.toml)은 neoforge 소스 세트의 리소스에 있다
tasks.named<ProcessResources>("processNeoforgeResources") {
    val modVersion = project.version
    val mcVersion = stonecutter.current.version
    inputs.property("version", modVersion)
    inputs.property("mcVersion", mcVersion)
    filesMatching("META-INF/neoforge.mods.toml") {
        expand("version" to modVersion, "mcVersion" to mcVersion)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = if (legacy) 21 else 25
    options.encoding = "UTF-8"
}

java {
    sourceCompatibility = if (legacy) JavaVersion.VERSION_21 else JavaVersion.VERSION_25
    targetCompatibility = if (legacy) JavaVersion.VERSION_21 else JavaVersion.VERSION_25
}

tasks.jar {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(neoforge.output, client.output) // 기본은 main 만 담는다

    // 코어(core/)와 kwik(QUIC)을 jar 에 번들링 — Fabric 노드와 같은 방식(순수 자바, 네이티브 없음)
    val coreJar = project(":core").tasks.named<Jar>("jar")
    dependsOn(coreJar)
    from(zipTree(coreJar.flatMap { it.archiveFile })) { exclude("META-INF/MANIFEST.MF") }
    from({
        configurations.runtimeClasspath.get().resolvedConfiguration.resolvedArtifacts
            .filter { it.moduleVersion.id.group in setOf("tech.kwik", "at.favre.lib", "com.io7m.repackage.io.whitfin") }
            .map { zipTree(it.file) }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF")
    }
    from(rootProject.file("LICENSE")) { rename { "${it}_instant-p2p-neoforge" } }
}
