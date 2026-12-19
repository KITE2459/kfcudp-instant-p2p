// 26.x(언옵퓨스케이티드) 전용 빌드스크립트 — settings.gradle.kts의 .buildscript()로 지정됨.
// 1.21.x용 build.gradle.kts와 갈라지는 지점:
//   · 플러그인이 net.fabricmc.fabric-loom-remap → net.fabricmc.fabric-loom(리매핑 없음)
//   · mappings(...) 선언 자체가 없음 — Mojang 공식 매핑이 Minecraft 아티팩트에 그대로 실려 있음
//   · modImplementation → implementation (리매핑 대상이 없으므로 일반 의존성과 동일)
//   · Java 25, Fabric Loader 0.19.5+
//   · mixin { useLegacyMixinAp = true }가 불필요 — 그 설정은 TinyRemapper의 인라인
//     리매핑이 우리 @Inject full-descriptor 타겟을 깨는 문제를 우회하려던 것이었는데,
//     26.x는 애초에 리매핑을 안 하므로 그 문제 자체가 없다.
plugins {
    id("net.fabricmc.fabric-loom") version "1.19.7"
    id("maven-publish")
}

evaluationDependsOn(":core") // 코어(마크·Fabric 에 의존하지 않는 순수 Java)가 먼저 평가돼야 아래에서 코어 jar 를 번들할 수 있다

version = property("mod.version") as String
group = property("mod.group") as String
base.archivesName = "instant-p2p-${stonecutter.current.version}"

repositories {
    mavenCentral()
}

// 언어·텍스처·약관·릴리스 노트 같은 공용 리소스는 src/ 밖 resources/ 에 둔다(모든 버전·로더가 같이 쓴다)
// Fabric 쪽 소스는 src/fabric/ 하나(클라이언트·전용 서버·공통 믹스인). Stonecutter 는 소스 세트 이름으로 src/<이름> 을 처리한다.
val fabric: SourceSet by sourceSets.creating {
    // 소스 위치(src/fabric/)는 Stonecutter 가 소스 세트 이름으로 찾아 버전별로 변환해 준다 — 경로를 직접 지정하지 않는다.
    resources.srcDir(rootProject.file("resources"))
}
fabric.compileClasspath += sourceSets.main.get().compileClasspath
fabric.runtimeClasspath += sourceSets.main.get().runtimeClasspath
sourceSets.main { runtimeClasspath += fabric.output } // 개발 실행(runClient·runServer)은 main 의 클래스패스로 돈다
configurations["fabricImplementation"].extendsFrom(configurations.implementation.get())
configurations["fabricCompileOnly"].extendsFrom(configurations.compileOnly.get())
configurations["fabricAnnotationProcessor"].extendsFrom(configurations.annotationProcessor.get())

loom {
    mods {
        create("instant-p2p") {
            sourceSet(fabric)
        }
    }

    // 디버그: ./gradlew ":<버전>:runClient" -PfakeRooms=84 → 방 목록에 가짜 방 84개(PublicRoomBrowser.FAKE_ROOMS)
    findProperty("fakeRooms")?.let { n -> runs.named("client") { vmArg("-Dkfcudp.debug.fakeRooms=$n") } }
    // 시그널링 서버 지정(-Psignaling=wss://HOST) — 기본은 P2PConfig.DEFAULT_SIGNALING. -PfakeRooms 와 함께 써도 된다.
    findProperty("signaling")?.let { n -> runs.named("client") { vmArg("-Dkfcudp.signaling=$n") } }
    // 개발 클라이언트 닉네임 고정 — 기본 KITE2459Player(-PdevName=다른이름 으로 바꾼다). 마크 기본은 실행마다 PlayerNNN 이라 서버의 정품 인증 예외 목록(offline-hosts.json)에 못 넣는다.
    val devName = (findProperty("devName") ?: "KITE2459Player").toString()
    // 실제 계정으로 시험할 때(온라인 모드 서버 접속 등) — 환경변수 KFC_DEV_UUID/KFC_DEV_TOKEN 이 있으면 정품 세션으로 실행한다(-PdevName 도 그 계정 이름으로)
    val devUuid = System.getenv("KFC_DEV_UUID"); val devToken = System.getenv("KFC_DEV_TOKEN")
    runs.named("client") {
        programArgs("--username", devName)
        if (!devUuid.isNullOrEmpty() && !devToken.isNullOrEmpty()) programArgs("--uuid", devUuid, "--accessToken", devToken, "--userType", "msa")
    }
    // 개발 클라이언트가 켜지자마자 싱글플레이 세계로 들어가게(-PquickPlay="New World") — 화면을 만지지 않고 시험할 때(백그라운드 실행).
    findProperty("quickPlay")?.let { n -> runs.named("client") { programArgs("--quickPlaySingleplayer", n.toString()) } }
    // 실행 폴더 분리(-PrunDir=run-guest) — 클라이언트 두 개(방장·접속자)를 같이 띄울 때 설정·동의 기록·로그가 섞이지 않게(server/ops/README.md 로컬 시험).
    findProperty("runDir")?.let { d -> runs.named("client") { runDir(d.toString()) } }
    // 개발 클라이언트 JVM 인수(-PvmArgs="-XX:-UseBASE64Intrinsics ...", 공백으로 구분) — 예: 이 PC 의 Java 가 JreGuard 에 막힐 때 그 안내대로 끈다.
    findProperty("vmArgs")?.let { a -> runs.named("client") { vmArgs(a.toString().split(" ").filter { it.isNotBlank() }) } }
    // 서버 어댑터 시험 — 전용 서버(runServer)의 실행 폴더(-PserverDir=run-server)·JVM 인수(-PserverVmArgs)·시그널링(-Psignaling 공용), 클라이언트가 서버 주소로 바로 접속(-PquickPlayMp=127.0.0.1:25577).
    findProperty("signaling")?.let { n -> runs.named("server") { vmArg("-Dkfcudp.signaling=$n") } }
    findProperty("serverDir")?.let { d -> runs.named("server") { runDir(d.toString()) } }
    findProperty("serverVmArgs")?.let { a -> runs.named("server") { vmArgs(a.toString().split(" ").filter { it.isNotBlank() }) } }
    findProperty("quickPlayMp")?.let { a -> runs.named("client") { programArgs("--quickPlayMultiplayer", a.toString()) } }
}

// 26.4 개발 실행은 Fabric Loader 0.20 이상이 필요하다(Fabric API 모듈이 그렇게 선언한다) — 그 이전 버전은 그대로 둔다.
val loaderVersion26x = if (stonecutter.current.version.startsWith("26.4")) "0.20.1" else project.property("loader_version_26x").toString()

dependencies {
    minecraft("com.mojang:minecraft:${stonecutter.current.version}")
    implementation("net.fabricmc:fabric-loader:$loaderVersion26x")
    implementation("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"] as String}")

    // 코어 — QUIC 터널·ICE·TURN·시그널링 전송(순수 Java, core/). QUIC(kwik)은 코어의 api 의존이라 같이 따라온다.
    // agent15 는 kwik 의 TLS 1.3 구현 — QUIC 은 레코드 프레이밍 없는 핸드셰이크 바이트가 필요해서 JDK SSLEngine 을 쓸 수 없다.
    implementation(project(":core"))
}

tasks.named<ProcessResources>("processFabricResources") {
    val modVersion = project.version
    val loaderDepends = ">=${project.property("loader_version_26x")}" // 모드 자체의 요구치는 그대로 — 26.4 는 Fabric API 가 0.20 을 요구한다. 올리면 병합 jar 가 모든 버전에서 0.20 을 요구하게 된다
    // jar마다 자기 버전에만 설치되게 고정 — 범위로 두면 다른 버전용 jar가 로드돼 믹스인/API 불일치로 튕긴다.
    val minecraftDepends = stonecutter.current.version
    val javaDepends = ">=25"
    inputs.property("version", modVersion)
    inputs.property("loaderDepends", loaderDepends)
    filesMatching("fabric.mod.json") {
        expand(
            "version" to modVersion,
            "loaderDepends" to loaderDepends,
            "minecraftDepends" to minecraftDepends,
            "javaDepends" to javaDepends,
        )
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

tasks.jar {
    val projectName = project.name
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    inputs.property("projectName", projectName)

    // 코어(core/)의 클래스를 jar 에 번들링 — 모든 마크 버전이 같은 바이트를 넣는다
    from(fabric.output)
    val coreJar = project(":core").tasks.named<Jar>("jar")
    dependsOn(coreJar)
    from(zipTree(coreJar.flatMap { it.archiveFile })) {
        exclude("META-INF/MANIFEST.MF")
    }

    // kwik(QUIC) 클래스를 jar 에 번들링 — 네이티브는 없다
    from({
        // runtimeClasspath 를 봐야 한다 — kwik POM 이 agent15/hkdf/siphash 를 runtime 스코프로
        // 선언하므로 compileClasspath 에는 안 올라오고, 그러면 게임에서 TlsStatusEventHandler
        // NoClassDefFoundError 가 난다. 마인크래프트/Fabric 은 아래 그룹 필터가 걸러낸다.
        configurations.runtimeClasspath.get().resolvedConfiguration.resolvedArtifacts
            .filter {
                it.moduleVersion.id.group in setOf(
                    // kwik + 그 의존(agent15 = TLS 1.3, hkdf, siphash). 전부 순수 자바 —
                    // libwebrtc 를 걷어내면서 네이티브 라이브러리가 하나도 없어졌다.
                    // ponytail: LGPL-3.0이라 배포판에서는 shading 대신 JiJ(중첩 jar)로 옮겨야 한다
                    "tech.kwik", "at.favre.lib", "com.io7m.repackage.io.whitfin",
                )
            }
            .map { zipTree(it.file) }
    }) {
        exclude("META-INF/*.SF")
        exclude("META-INF/*.DSA")
        exclude("META-INF/*.RSA")
        exclude("META-INF/MANIFEST.MF")
    }

    from(rootProject.file("LICENSE")) {
        rename { "${it}_$projectName" }
    }
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
        }
    }
    repositories {}
}
