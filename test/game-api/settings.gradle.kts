// 실험(test/): Minecraft 를 전혀 모르는 game-api 포트 위에 기능 로직(AdmitGate)을 다시 써 본다. Loom·Stonecutter 없이 몇 초에 컴파일·시험된다.
rootProject.name = "game-api-experiment"
include(":core")
project(":core").projectDir = file("../../core")
