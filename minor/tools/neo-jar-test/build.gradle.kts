// 통합 jar 를 NeoForge 클라이언트에 얹어 보는 시험 — 배포된 jar(모드)를 개발 클라이언트의 클래스패스에 올린다(소스는 없다). 사용법은 README.md.
//   ./gradlew -p tools/neo-jar-test runClient -PmodJar=<jar 절대경로> -Pnf=26.3.0.118      (JAVA_HOME 은 Java 25)
plugins {
    id("net.neoforged.moddev") version "2.0.149"
    id("java-library")
}
repositories {
    mavenCentral()
    maven("https://maven.neoforged.net/releases")
}
neoForge {
    version = (findProperty("nf") ?: "26.3.0.118").toString()
    runs {
        create("client") {
            client()
            gameDirectory = layout.projectDirectory.dir((findProperty("runDir") ?: "run").toString())
            programArguments.addAll("--username", (findProperty("devName") ?: "KITE2459Player1").toString())
            findProperty("quickPlay")?.let { n -> programArguments.addAll("--quickPlaySingleplayer", n.toString()) }
            jvmArguments.add("-Dkfcudp.signaling=${findProperty("signaling") ?: "wss://kite-private-cloud.kro.kr:444"}")
            findProperty("vmArgs")?.let { a -> jvmArguments.addAll(a.toString().split(" ").filter { it.isNotBlank() }) }
        }
    }
}
dependencies {
    // 26.x 는 jar 를 클래스패스에 올리면 모드로 읽힌다. 21.x(1.21.x)는 그렇지 않아 실행 폴더의 mods/ 에 jar 를 직접 넣는다(README).
    if (!(findProperty("nf") ?: "26.3.0.118").toString().startsWith("21.")) runtimeOnly(files(property("modJar") as String))
}
java {
    toolchain.languageVersion = JavaLanguageVersion.of((findProperty("java") ?: "25").toString().toInt())
}
