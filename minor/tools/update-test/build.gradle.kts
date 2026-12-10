// 자동 업데이트 시험 — 배포된 jar(옛 버전)를 모드로 얹은 마인크래프트 1.21.5 클라이언트(개발 소스는 없다). 사용법은 README.md.
//   ./gradlew -p tools/update-test runClient -PmodJar=<옛 jar 절대경로>        (JAVA_HOME 은 보안 수정이 들어간 JDK)
// 시그널링은 테스트 서버(:444) — 새 버전을 테스트 서버에 게시한 뒤 시험한다.
plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.16-SNAPSHOT"
}
repositories {
    mavenCentral()
    maven("https://maven.fabricmc.net/")
}
dependencies {
    minecraft("com.mojang:minecraft:1.21.5")
    mappings("net.fabricmc:yarn:1.21.5+build.1:v2")
    modImplementation("net.fabricmc:fabric-loader:0.19.5") // 통합 jar 는 가장 높은 로더 요구(26.x 의 0.19.5)를 따른다
    modRuntimeOnly("net.fabricmc.fabric-api:fabric-api:0.128.2+1.21.5")
    modRuntimeOnly(files(property("modJar") as String))
}
loom {
    runs {
        named("client") {
            runDir("run")
            programArgs("--username", "KITE2459Player") // 테스트 서버 offline-hosts.json 에 있는 이름
            vmArgs("-Dkfcudp.signaling=wss://kite-private-cloud.kro.kr:444", "-XX:-UseBASE64Intrinsics", "-Xmx1200M")
        }
    }
}
