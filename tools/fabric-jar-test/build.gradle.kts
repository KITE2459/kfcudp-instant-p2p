plugins { id("net.fabricmc.fabric-loom") version "1.17-SNAPSHOT" }
repositories { mavenCentral(); maven("https://maven.fabricmc.net/") }
dependencies {
    minecraft("com.mojang:minecraft:26.3")
    implementation("net.fabricmc:fabric-loader:0.19.5")
    runtimeOnly("net.fabricmc.fabric-api:fabric-api:0.160.5+26.3")
    runtimeOnly(files("D:/mod-build/kfc-udplib/versions/all/instant-p2p-1.7.5.jar"))
}
loom { runs { named("client") {
    runDir("run")
    programArgs("--username", "KITE2459Player4")
    vmArgs("-Dkfcudp.signaling=wss://kite-private-cloud.kro.kr:444", "-Dkfcudp.dev.auto=list", "-XX:-UseBASE64Intrinsics", "-Xmx1200M")
} } }
