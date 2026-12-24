// Built once per Minecraft version (see settings.gradle.kts): jar NAME-VERSION+MINECRAFT-fabric.jar
plugins {
    id("dev.kikugie.loom-back-compat")
}

val mc: String = sc.current.version
val modVersion = rootProject.property("mod_version").toString()
val javaVersion = if (sc.current.parsed >= "26.1") 25 else 21

version = "$modVersion+$mc-fabric"
group = "net.kinggregv.mossfarmfix"
base.archivesName = "moss-farm-fix"

loom {
    runConfigs.all {
        runDir = "../../run/$mc"
    }
}

// Maven Central answers 429 when several builds run at once, and Gradle then fails instead of
// trying another repository: every Maven Central repository (Loom adds its own) uses Google's copy.
repositories.configureEach {
    if (this is MavenArtifactRepository && url.toString().startsWith("https://repo.maven.apache.org")) {
        setUrl("https://maven-central.storage-download.googleapis.com/maven2/")
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$mc")
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
}

java {
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

tasks {
    withType<JavaCompile>().configureEach {
        options.release = javaVersion
        options.encoding = "UTF-8"
    }

    processResources {
        val props = mapOf(
            "version" to modVersion,
            "minecraft" to sc.properties["mod.mc_compat"].toString(),
            "java" to javaVersion.toString(),
            "java_level" to "JAVA_$javaVersion",
        )
        props.forEach { (key, value) -> inputs.property(key, value) }
        filesMatching(listOf("fabric.mod.json", "*.mixins.json")) { expand(props) }
    }

    withType<Jar>().configureEach {
        from(rootProject.file("LICENSE")) { rename { "${it}_moss-farm-fix" } }
    }
}
