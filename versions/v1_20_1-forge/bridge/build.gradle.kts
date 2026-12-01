plugins {
    alias(libs.plugins.forgegradle)
    alias(libs.plugins.forge.renamer)
    id("meldrite.java")
}

val target = checkNotNull(project.ownedMeldriteTarget)
useMeldriteNativeSources()
val accessTransformer = meldriteForgeAccessTransformer()
configureMeldriteForgeMavenizer(target, accessTransformer)

minecraft { mappings("official", target.minecraftVersion) }
repositories {
    minecraft.mavenizer(this).metadataSources {
        gradleMetadata()
        mavenPom()
    }
    maven(fg.forgeMaven)
    maven(fg.minecraftLibsMaven)
}
val forgeDependency = minecraft.dependency("net.minecraftforge:forge:${target.minecraftVersion}-${libs.versions.forge1201.get()}")
configureMeldriteForgeDependency(target, forgeDependency)
dependencies {
    implementation(forgeDependency)
    api(project(":bridge-spi"))
    api(project(":extension-api"))
}

renamer.mappings(minecraft.dependency.toSrg)
renamer.classes(tasks.named<Jar>("jar")) {
    archiveClassifier = "srg"
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(target.javaFeature))
    })
}
tasks.named("assemble") { dependsOn("renameJar") }

// The isolated server double belongs only to the standalone harness JVM.
val isolatedBridgeTest by tasks.registering(Exec::class) {
    group = "verification"
    description = "Run the isolated execution and lifecycle bridge regression harness."
    val launcher = javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(target.javaFeature))
    }
    doFirst {
        val forgeJar = configurations.getByName("compileClasspath").files.single {
            it.name == "forge-${target.minecraftVersion}-${libs.versions.forge1201.get()}.jar"
        }
        commandLine(
            "python3", layout.projectDirectory.file("src/test/run_tests.py").asFile.absolutePath,
            "--java-home", launcher.get().metadata.installationPath.asFile.absolutePath,
            "--forge-jar", forgeJar.absolutePath
        )
    }
}

val forgeTestClasses = layout.buildDirectory.dir("generated/forge-test-events")
val prepareForgeTestEvents by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Apply the locked Forge EventBus transformer for native bootstrap tests."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("dev.meldrite.v1201.forge.bridge.PrepareForgeTestEvents")
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(target.javaFeature))
    })
    inputs.files(classpath)
    outputs.dir(forgeTestClasses)
    doFirst {
        val forgeJar = configurations.getByName("compileClasspath").files.single {
            it.name == "forge-${target.minecraftVersion}-${libs.versions.forge1201.get()}.jar"
        }
        args(forgeJar.absolutePath, forgeTestClasses.get().asFile.absolutePath)
    }
}

tasks.named<Test>("test") {
    dependsOn(isolatedBridgeTest, prepareForgeTestEvents)
    classpath = files(forgeTestClasses) + classpath
}
