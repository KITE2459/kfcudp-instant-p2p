// 코어 — 마인크래프트·Fabric 에 의존하지 않는 순수 Java(QUIC 터널·ICE·TURN·시그널링 전송·공개 방 공지).
// 클라이언트 모드, (앞으로) Fabric 서버 모드·Paper 플러그인·Velocity 플러그인이 같은 코어를 쓴다. 마크 버전마다 따로 컴파일하지 않고 한 번만 컴파일해서
// 모든 버전 jar 에 같은 바이트로 들어간다(Java 21 바이트코드 — 1.21.x 와 26.x 둘 다 읽는다).
//
// 마인크래프트에 있는 라이브러리(slf4j·gson)는 compileOnly 다 — 런타임에는 게임·서버가 준다. QUIC(kwik)만 코어가 들고 가서 jar 에 번들된다.
plugins {
    `java-library`
}

repositories {
    mavenCentral()
}

dependencies {
    // QUIC — 순수 자바(kwik). 네이티브 없음. agent15(TLS 1.3)·hkdf·siphash 는 kwik 의 runtime 의존이라 번들할 때 runtimeClasspath 를 본다.
    api("tech.kwik:kwik:0.11")
    // 게임·서버가 이미 가진 것 — 가장 오래된 지원 버전(1.21)의 것에 맞춰 컴파일한다
    compileOnly("org.slf4j:slf4j-api:2.0.9")
    compileOnly("com.google.code.gson:gson:2.10.1")

    // 단위 테스트 — 게임 없이 몇 초에 돈다(./gradlew :core:test). gson·slf4j 는 런타임에 게임이 주므로 테스트에는 직접 넣는다.
    testImplementation(platform("org.junit:junit-bom:5.10.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("com.google.code.gson:gson:2.10.1")
    testRuntimeOnly("org.slf4j:slf4j-nop:2.0.9")
}

tasks.test {
    useJUnitPlatform()
    // 밴·허용·OP 목록은 작업 폴더 기준 config/instant-p2p/ 에 파일을 쓴다 — 저장소를 어지럽히지 않게 빌드 폴더에서 돈다.
    workingDir = layout.buildDirectory.dir("test-work").get().asFile.also { it.mkdirs() }
    // 사례 파일(tools/shield-cases.json) 위치
    systemProperty("repo.root", projectDir.parentFile.parentFile.absolutePath) // src/core 의 부모의 부모 = 저장소 루트(다른 빌드가 core 를 끌어 써도 같다)
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

// 소스 위치 — 이 모듈은 src/<이름>/ 아래에 java·resources(·test)를 바로 둔다(Gradle 기본 src/main/java 가 아니다).
sourceSets {
    main {
        java.setSrcDirs(listOf("java"))
        resources.setSrcDirs(listOf("resources"))
    }
    test {
        java.setSrcDirs(listOf("test"))
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
}

// 서버 모드 하니스 — 게임 없이 아무 마크 서버의 포트를 터널로 연다(ServerProbe). 사용: gradlew :core:serverProbe -Pargs="<설정폴더> <host:port> [오프라인닉네임] [public]"
tasks.register<JavaExec>("serverProbe") {
    group = "verification"
    classpath = sourceSets.main.get().runtimeClasspath + configurations.compileClasspath.get() +
            // slf4j 구현은 없어도 되지만(로그 생략) gson 은 compileClasspath 에 있다
            files()
    mainClass = "kfc.udp.core.server.ServerProbe"
    args = (findProperty("args") as String? ?: "").split(" ").filter { it.isNotBlank() }
    systemProperty("kfcudp.signaling", System.getProperty("kfcudp.signaling") ?: findProperty("signaling") as String? ?: "wss://kite-private-cloud.kro.kr")
}

// 정품 로그인 자체 시험 — 가짜 마이크로소프트·Xbox·마인크래프트 서버를 로컬에 띄워 로그인·갱신·오류 경로를 확인한다(MsLoginProbe)
tasks.register<JavaExec>("loginProbe") {
    group = "verification"
    classpath = sourceSets.main.get().runtimeClasspath + configurations.compileClasspath.get()
    mainClass = "kfc.udp.core.auth.MsLoginProbe"
}

// 하니스를 gradle 밖에서 여러 개 띄우려고 실행 클래스패스를 출력한다 — java -cp "<출력>" kfc.udp.core.server.ServerProbe ...
tasks.register("probeClasspath") {
    doLast { println("CP=" + (sourceSets.main.get().runtimeClasspath + configurations.compileClasspath.get()).asPath) }
}
