plugins {
    java
}

group = "com.firegartmc"
version = "1.1.0"
description = "Buzón de escucha entre jugadores. No es un servicio de emergencia ni sustituye a profesionales."

val paperVersion = providers.gradleProperty("paperVersion").get()
val floodgateVersion = providers.gradleProperty("floodgateVersion").get()
val sqliteVersion = providers.gradleProperty("sqliteVersion").get()

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") { name = "papermc" }
    maven("https://repo.opencollab.dev/main/") { name = "opencollab" }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperVersion")
    // Opcional en el servidor: trae también Cumulus.
    compileOnly("org.geysermc.floodgate:api:$floodgateVersion")
    // En el servidor lo resuelve Paper mediante "libraries" de plugin.yml.
    compileOnly("org.xerial:sqlite-jdbc:$sqliteVersion")

    testImplementation("io.papermc.paper:paper-api:$paperVersion")
    testImplementation("org.geysermc.floodgate:api:$floodgateVersion")
    testImplementation("org.xerial:sqlite-jdbc:$sqliteVersion")
    testImplementation("org.junit.jupiter:junit-jupiter:6.0.3")
    testImplementation("org.mockito:mockito-core:5.22.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.0.3")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks {
    compileJava {
        options.encoding = "UTF-8"
        options.release = 25
        options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-classfile", "-parameters"))
    }

    compileTestJava {
        options.encoding = "UTF-8"
    }

    processResources {
        filteringCharset = "UTF-8"
        val valores = mapOf(
            "version" to project.version,
            "descripcion" to project.description,
            "sqlite" to sqliteVersion,
        )
        inputs.properties(valores)
        filesMatching("plugin.yml") { expand(valores) }
    }

    test {
        useJUnitPlatform()
        jvmArgs("-XX:+EnableDynamicAgentLoading", "--enable-native-access=ALL-UNNAMED")
        testLogging { events("failed", "skipped") }
    }

    jar {
        archiveBaseName = "MDA-Pl"
    }
}
