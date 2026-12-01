plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.16-SNAPSHOT"
}

repositories { mavenCentral() }

loom {
    mixin { useLegacyMixinAp = true }
    mods {
        create("instant-p2p") {
            sourceSet(sourceSets["main"])
        }
    }
}

// gen.py 가 Stonecutter 분기를 풀어서 만든 소스(Mojang 이름 쪽 선택)
sourceSets {
    main { java.setSrcDirs(listOf("gen/main/java", "gen/client/java")); resources.setSrcDirs(listOf("gen/main/resources", "gen/client/resources", "../../resources")) }
}

dependencies {
    minecraft("com.mojang:minecraft:${property("mc")}")
    mappings(loom.officialMojangMappings())          // ← 실험의 핵심: Yarn 이 아니라 Mojang 공식 이름
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("fapi")}")
    implementation(project(":core"))
}

tasks.withType<JavaCompile>().configureEach { options.release = 21; options.encoding = "UTF-8"; options.compilerArgs.addAll(listOf("-Xmaxerrs", "5000")) }
java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
