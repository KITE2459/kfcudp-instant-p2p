import org.gradle.api.tasks.bundling.AbstractArchiveTask
import java.security.MessageDigest

plugins {
    id("dev.kikugie.stonecutter")
}

stonecutter active "1.21.5"

// NeoForge 노드(<버전>-neoforge)는 통합 jar 재료(Fabric)와 따로 빌드한다 — Fabric 쪽 반복은 이 목록만 본다.
val fabricVersions = stonecutter.versions.filter { !it.project.endsWith("-neoforge") }
val neoVersions = stonecutter.versions.filter { it.project.endsWith("-neoforge") } // 통합 jar 의 NeoForge 재료

/**
 * 각 버전 서브프로젝트가 만든 최종 jar 산출물을 build/per-version/ 으로 모은다(통합 jar 재료 — mergeJars).
 * <p>
 * build/libs/를 뒤져서 "*.jar면 다 복사"하던 예전 방식은 Gradle이 archivesName이나
 * mod 버전을 바꿔도 이전 산출물을 build/libs/에서 자동으로 안 지우는 탓에, 이름
 * (kfcudp- vs instant-p2p-)이든 버전(1.0.11 vs 1.0.12)이든 뭔가 바뀔 때마다 옛
 * 산출물과 새 산출물이 같이 쌓였다. 최종 산출물 태스크의 출력(archiveFile)을 직접
 * 참조하면 파일명 패턴과 무관하게 "이번 빌드가 실제로 만든 파일"만 정확히 잡혀
 * 이 문제 자체가 재발하지 않는다.
 * <p>
 * 1.21.x(옵퓨스케이티드)는 remapJar가 최종 산출물이지만, 26.x(언옵퓨스케이티드)는
 * 리매핑 자체가 없어서 jar가 곧 최종 산출물이다 — 버전 문자열로 어느 태스크를
 * 봐야 할지 분기한다.
 */
val collectAllVersionJars by tasks.registering {
    // 버전별 jar 는 이제 통합 jar 의 재료일 뿐이라 배포 폴더(versions/all)가 아니라 루트 build/ 에 둔다.
    val collectDir = rootProject.layout.buildDirectory.dir("per-version")
    val jarTasks = fabricVersions.map { v ->
        val taskName = if (v.project.startsWith("26.")) "jar" else "remapJar"
        project(":${v.project}").tasks.named(taskName)
    }
    // 모으고 나면 각 버전 build/libs는 같은 jar 사본(+sources jar, 옛 버전 jar)일 뿐이라 지운다.
    // 다음 빌드 때 jar/remapJar가 다시 돌긴 하지만 컴파일 결과는 캐시돼 있어 금방 끝난다.
    val libsDirs = fabricVersions.map { v -> project(":${v.project}").layout.buildDirectory.dir("libs") }
    fabricVersions.forEach { v -> dependsOn("${v.project}:build") }
    val neoJarTasks = neoVersions.map { v -> project(":${v.project}").tasks.named("jar") }
    neoVersions.forEach { v -> dependsOn("${v.project}:jar") }

    doLast {
        val out = collectDir.get().asFile
        out.deleteRecursively() // 옛 모드 버전의 재료가 남지 않게
        out.mkdirs()
        jarTasks.forEach { taskProvider ->
            val archiveFile = (taskProvider.get() as AbstractArchiveTask).archiveFile.get().asFile
            if (archiveFile.exists()) archiveFile.copyTo(out.resolve(archiveFile.name), overwrite = true)
        }
        neoJarTasks.forEach { taskProvider ->
            val archiveFile = (taskProvider.get() as AbstractArchiveTask).archiveFile.get().asFile
            if (archiveFile.exists()) archiveFile.copyTo(out.resolve(archiveFile.name), overwrite = true)
        }
        libsDirs.forEach { it.get().asFile.deleteRecursively() }
        println("버전별 jar: ${out.absolutePath}")
    }
}

/**
 * 통합 jar — 1.21.x·26.x 17개 버전(Fabric)과 Paper·Velocity 플러그인을 jar 하나로 합친다(tools/MergeJars.java 주석).
 * 결과: versions/all/instant-p2p-<모드 버전>.jar
 * 병합기는 ASM 이 필요해서 따로 받은 ASM 으로 JDK 소스 실행(java X.java)을 한다 — 빌드 스크립트
 * 클래스패스에 ASM 을 올리면 Loom 이 쓰는 ASM 과 섞인다.
 */
repositories { mavenCentral() }
val mergeTool by configurations.creating
dependencies { mergeTool("org.ow2.asm:asm-commons:9.8") }

val mergeJars by tasks.registering {
    group = "build"
    dependsOn(collectAllVersionJars, ":paper:jar", ":velocity:jar") // Paper·Velocity 플러그인도 같은 jar 에 담는다(NeoForge 노드 jar 는 collectAllVersionJars 가 모은다)
    val toolCp = mergeTool
    val root = rootProject.layout.projectDirectory.asFile
    val perVersion = rootProject.layout.buildDirectory.dir("per-version")
    // 1.21.x 를 먼저 — 공유 코드는 앞 jar 것을 쓰는데 Java 21 바이트코드여야 두 시대 모두에서 읽힌다
    val versions = fabricVersions.map { it.project }.sortedBy { it.startsWith("26.") }
    val neoMcVersions = neoVersions.map { it.version } // NeoForge 노드의 마크 버전(프로젝트 이름은 <버전>-neoforge)
    doLast {
        val modVersion = Regex("""mod\.version\s*=\s*"([^"]+)"""")
            .find(root.resolve("stonecutter.properties.toml").readText())!!.groupValues[1]
        val java = File(System.getProperty("java.home"), "bin/java").absolutePath
        val out = root.resolve("versions/all/instant-p2p-$modVersion.jar")
        val inputs = versions.map { v -> "$v=" + perVersion.get().asFile.resolve("instant-p2p-$v-$modVersion.jar").absolutePath } +
                neoMcVersions.map { v -> "neo:$v=" + perVersion.get().asFile.resolve("instant-p2p-neoforge-$v-$modVersion.jar").absolutePath } +
                listOf("paper", "velocity").map { m -> "+" + root.resolve("$m/build/libs/instant-p2p-$m.jar").absolutePath }
        val p = ProcessBuilder(listOf(java, "-cp", toolCp.resolve().joinToString(File.pathSeparator),
                root.resolve("tools/MergeJars.java").absolutePath, out.absolutePath) + inputs)
            .inheritIO().start()
        check(p.waitFor() == 0) { "통합 jar 병합 실패" }
        println("통합 jar: ${out.absolutePath}")
        // 서버 client-policy.json 의 builds 에 넣는 값 — 배포할 바로 이 파일의 SHA-256 (BuildProof 가 같은 값을 계산해 보낸다)
        val sha = MessageDigest.getInstance("SHA-256").digest(out.readBytes()).joinToString("") { "%02x".format(it) }
        println("SHA-256: $sha  ${out.name}")
        println("  → 서버 client-policy.json 의 \"builds\" 에 위 값을 추가하세요(배포할 이 파일 그대로여야 합니다).")
        // 배포할 때 jar 와 같이 올리는 SHA256SUMS.txt — 받은 사람이 `sha256sum -c SHA256SUMS.txt` 로 공식 파일인지 확인할 수 있다(가짜 jar 구별).
        // 같은 파일 이름의 옛 줄은 바꾸고 다른 버전 줄은 남긴다.
        val sums = out.parentFile.resolve("SHA256SUMS.txt")
        val kept = if (sums.exists()) sums.readLines().filter { it.isNotBlank() && !it.endsWith("  ${out.name}") } else emptyList()
        sums.writeText((kept + "$sha  ${out.name}").sorted().joinToString("\n", postfix = "\n"))
        println("SHA256SUMS: ${sums.absolutePath}")
        // jar 를 낼 때마다 서명한다 — 매니페스트(update-manifest.json)를 jar 옆에 만들고 update-manifest.sig 로 서명한다(서명 키는 이 PC 에만 있다).
        // 키가 없으면 빌드를 멈춘다. 서명하지 않는 곳(CI)만 SKIP_SIGN=1.
        if (System.getenv("SKIP_SIGN") == "1") {
            println("경고: SKIP_SIGN=1 — 서명하지 않았다(이 jar 는 업데이트로 배포할 수 없다)")
        } else {
            val sp = ProcessBuilder(releaseBash(), root.resolve("server/tools/sign-release.sh").absolutePath, "build", out.absolutePath)
                .also { pb -> if (System.getProperty("os.name").startsWith("Windows")) pb.environment()["SHELLOPTS"] = "igncr" }
                .inheritIO().start()
            check(sp.waitFor() == 0) { "jar 서명 실패 — 서명 키(server/local/keys)·jq·openssl 을 확인한다(서명 없이 내려면 SKIP_SIGN=1)" }
            println("서명됨: ${out.parentFile.resolve("update-manifest.sig").absolutePath}")
        }
    }
}

tasks.register("buildAllVersions") {
    group = "build"
    description = "모든 Stonecutter 버전을 빌드하고 versions/all/ 에 통합 jar 1개를 만든다."
    dependsOn(collectAllVersionJars, mergeJars)
}

/**
 * 루트 프로젝트 자체엔 원래 build 태스크가 없다(Loom이 각 버전 서브프로젝트에만
 * 적용됨). 그런데 Gradle은 태스크를 경로 없이 이름만("build")으로 실행하면 그
 * 이름을 가진 태스크를 하위 트리 전체에서 찾아 실행한다 — 그래서 IntelliJ Gradle
 * 도구창의 "kfc-udplib [build]"(=경로 $PROJECT_DIR$, 태스크명 build)를 눌러도
 * 실제로는 7개 버전 build가 전부 돌아가는데, 결과는 각자 자기 build/libs/에만
 * 남고 모아주는 로직을 안 탔다. 루트에 이 이름으로 태스크를 만들어 같은 이름
 * 매칭에 걸리게 하고, 끝나면 자동으로 모으게 한다.
 * ":1.21.5:build"처럼 경로를 직접 지정하는 day-to-day 빌드는 이 태스크와 무관하게
 * 그 서브프로젝트만 빌드된다 — 영향 없음.
 */
tasks.register("build") {
    group = "build"
    fabricVersions.forEach { v -> dependsOn("${v.project}:build") }
    finalizedBy(collectAllVersionJars, mergeJars)
}

/**
 * ./gradlew release — 서명된 릴리스를 한 번에(server/tools/build-mod-release.sh 와 같은 일, Git Bash 에서 실행).
 * 순서: releasePreflight(서명 키·릴리스 노트·커밋하지 않은 소스·이미 낸 버전을 본다) → 모든 버전 빌드·통합 jar(mergeJars) → release(서명·확인·확정).
 * 점검이 빌드보다 먼저 돌게 순서만 정한다 — 평범한 ./gradlew build 에는 영향이 없다. 서명은 jar 가 아니라 매니페스트에 하므로 build 만으로는 서명된 릴리스가 나오지 않는다.
 * PUBLISH=test 환경변수를 주면 확정한 뒤 테스트 서버에 바로 게시한다(HOST·PORT·SSH_KEY_FILE 필요).
 */
val releaseScript = "server/tools/build-mod-release.sh"

// 윈도우에서 맨 이름 "bash" 는 시스템 폴더의 WSL bash 가 먼저 잡힌다(CreateProcess 가 PATH 보다 System32 를 먼저 본다) — Git for Windows 의 bash 를 직접 가리킨다.
fun releaseBash(): String {
    if (!System.getProperty("os.name").startsWith("Windows")) return "bash"
    val candidates = listOfNotNull(System.getenv("EXEPATH")?.let { "$it/usr/bin/bash.exe" },
        "C:/Program Files/Git/usr/bin/bash.exe", "C:/Program Files (x86)/Git/usr/bin/bash.exe")
    return candidates.firstOrNull { File(it).exists() } ?: error("Git for Windows 의 bash.exe 를 못 찾았다(WSL 의 bash 는 쓰지 않는다)")
}
// Git 의 bash 는 CRLF 로 체크아웃된 스크립트의  을 igncr 로 무시한다(Git Bash 쉘은 이 값을 이미 갖고 있다)
fun releaseEnv(exec: Exec) { if (System.getProperty("os.name").startsWith("Windows")) exec.environment("SHELLOPTS", "igncr") }

val releasePreflight by tasks.registering(Exec::class) {
    group = "release"
    description = "릴리스 시작 전 점검 — 서명 키·릴리스 노트·커밋하지 않은 소스·이미 낸 버전."
    workingDir = rootProject.layout.projectDirectory.asFile
    releaseEnv(this)
    commandLine(releaseBash(), releaseScript, "preflight")
}

tasks.register("release", Exec::class) {
    group = "release"
    description = "점검 → 모든 버전 빌드·통합 jar → 매니페스트 서명·확인 → server/local/releases/<버전> 확정(전부 성공했을 때만)."
    dependsOn(releasePreflight, mergeJars)
    workingDir = rootProject.layout.projectDirectory.asFile
    environment("FROM_GRADLE", "1")
    releaseEnv(this)
    commandLine(releaseBash(), releaseScript, "finish")
}

// 점검이 컴파일을 포함한 어떤 빌드 작업보다도 먼저 돌게 한다 — build 만이 아니라 서브프로젝트의 모든 작업에 건다(mustRunAfter 는 순서만 정하므로 평범한 빌드에는 영향이 없다)
gradle.projectsEvaluated {
    fabricVersions.forEach { v ->
        project(":${v.project}").tasks.configureEach { mustRunAfter(releasePreflight) }
    }
    collectAllVersionJars.configure { mustRunAfter(releasePreflight) }
}
