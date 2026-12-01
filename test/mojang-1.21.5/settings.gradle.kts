// 실험(test/): Stonecutter 없이, 1.21.5 를 Yarn 이 아니라 Mojang 공식 이름으로 컴파일해 본다. 저장소의 core 는 그대로 쓴다.
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
    }
}

rootProject.name = "mojang-1.21.5-experiment"

include(":core")
project(":core").projectDir = file("../../src/core")
