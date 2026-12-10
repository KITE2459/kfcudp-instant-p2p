plugins { id("net.fabricmc.fabric-loom") version "1.19.7" }
repositories { mavenCentral(); maven("https://maven.fabricmc.net/") }
dependencies {
    minecraft("com.mojang:minecraft:26.4")
    implementation("net.fabricmc:fabric-loader:0.20.1")
    runtimeOnly("net.fabricmc.fabric-api:fabric-api:0.169.2+26.4")
    runtimeOnly(files("D:/mod-build/kfc-udplib/versions/dev/instant-p2p-1.9-dev.jar"))
}
loom { runs { named("client") {
    runDir("run")
    programArgs("--username", "KITE2459Player4")
    vmArgs("-Dkfcudp.signaling=wss://kite-private-cloud.kro.kr:444", "-XX:-UseBASE64Intrinsics", "-Xmx1200M")
} } }
