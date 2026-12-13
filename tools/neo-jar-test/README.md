# 통합 jar 의 NeoForge 쪽 시험

배포되는 통합 jar(`versions/all/instant-p2p-<버전>.jar`)를 NeoForge 개발 클라이언트의 클래스패스에 올려 실행한다(소스는 없다 — 묶음 고르기·믹스인·진입점이 jar 안에서 맞는지 본다).

```
JAVA_HOME=<JDK 25> ./gradlew -p tools/neo-jar-test runClient -PmodJar=<jar 절대경로> -Pnf=<NeoForge 빌드 번호> [-PquickPlay=세계] "-PvmArgs=-Dkfcudp.dev.auto=pause"
```

`-Pnf` 는 `stonecutter.properties.toml` 의 `["<버전>-neoforge"]` 값(예: 26.3.0.118). 서버는 이 프로젝트가 아니라 진짜 NeoForge 서버를 설치해(maven.neoforged.net 의 installer) `mods/` 에 jar 를 넣고 시험한다.
