plugins {
    id("com.gtnewhorizons.retrofuturagradle") version "2.0.6"
}

group = "skycore"
version = "0.4.0"

base {
    archivesName.set("SkyCore-1.12.2")
}

minecraft {
    mcVersion = "1.12.2"
    username = "Developer"
}

repositories {
    mavenCentral()
    maven { url = uri("https://maven.minecraftforge.net/") }
}

dependencies {
    // coremod 用的 ASM（生产环境由 Forge 自带的 asm-debug-all:5.2 提供）
    compileOnly("org.ow2.asm:asm-debug-all:5.2")
}

java {
    // 产物必须是 Java 8 字节码。不指定 vendor —— JDK 8 由 CI 装好并把路径告诉 Gradle。
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(8))
    }
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.isFork = true
    options.forkOptions.jvmArgs = listOf("-Xmx4G")
}

tasks.withType<Jar> {
    manifest {
        attributes(
            "Implementation-Title" to "SkyCore",
            "Implementation-Version" to project.version,
            "FMLCorePlugin" to "skycore.core.SkyCorePlugin",
            "FMLCorePluginContainsFMLMod" to "true"
        )
    }
}
