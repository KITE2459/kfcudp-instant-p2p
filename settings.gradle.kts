pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.neoforged.net/releases") // ModDevGradle(NeoForge 노드)
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.9.8"
}

stonecutter {
    create(rootProject) {
        // Era 1: 옵퓨스케이티드 + Yarn 매핑 구간 (기본 build.gradle.kts 사용).
        // versions(a, b)는 범위가 아니라 명시된 버전만 노드로 만든다 — 중간 패치를 다 나열해야 함.
        versions("1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4",
                "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11")
            .buildscript("gradle/build-fabric-1.21.gradle.kts")

        // Era 2: 26.1부터 Minecraft가 완전히 언옵퓨스케이티드로 바뀌어 Yarn 자체가 없어졌다.
        // Loom 플러그인도 net.fabricmc.fabric-loom-remap → net.fabricmc.fabric-loom(리매핑 없음)으로
        // 교체되고, Mojang 공식 매핑을 그대로 쓴다 — 완전히 다른 빌드 로직이 필요해서 별도
        // 빌드스크립트로 분리한다(Stonecutter의 .buildscript() 기능).
        versions("26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4", "26.4.1")
            .buildscript("gradle/build-fabric-26x.gradle.kts")

        // NeoForge — 같은 src/ 를 쓰는 별도 노드(프로젝트 이름 <버전>-neoforge, 마크 버전은 앞부분). 빌드는 build-neoforge.gradle.kts.
        // Fabric API 를 쓰는 코드는 src/neoforge/ 의 같은 이름 호환 클래스가 받아 준다(NeoForge 이벤트로 연결).
        for (v in listOf("1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11",
                          "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4", "26.4.1")) version("$v-neoforge", v).buildscript("gradle/build-neoforge.gradle.kts")

        vcsVersion = "1.21.5"
    }
}

rootProject.name = "kfcudp-instant-p2p"

// 코어 — 마크·Fabric 에 의존하지 않는 순수 Java(src/core/). 모든 마크 버전이 같은 코어를 쓴다.
// 모듈은 src/<이름>/ 아래에 둔다(core·paper·velocity — 폴더 이름이 곧 역할).
for (m in listOf("core", "velocity", "paper")) {
    include(m)
    project(":$m").projectDir = file("src/$m")
}
