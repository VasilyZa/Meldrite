import org.gradle.api.Project
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.compile.JavaCompile

/** Each Target compiles the version's native sources with its own Minecraft toolchain. */
fun Project.useMeldriteNativeSources() {
    val target = checkNotNull(ownedMeldriteTarget)
    val directory = checkNotNull(target.sharedNativeDirectory) { "No shared native sources for ${target.id}" }
    val part = when (path) {
        target.bridgeProject -> "bridge"
        target.bootstrapProject -> "bootstrap"
        else -> error("Shared native sources are only consumed by bridge and bootstrap projects ($path)")
    }
    extensions.getByType(SourceSetContainer::class.java).configureEach {
        val sources = rootProject.file("$directory/$part/src/$name")
        if (sources.resolve("java").isDirectory) java.srcDir(sources.resolve("java"))
        if (sources.resolve("resources").isDirectory) resources.srcDir(sources.resolve("resources"))
    }
}

/** Both native Targets package the same optional Java 17 vector kernels. */
fun Project.useMeldriteNativeVectorSources(): SourceSet {
    val sourceSets = extensions.getByType(SourceSetContainer::class.java)
    val vector = sourceSets.create("vector")
    val compileMain = tasks.named("compileJava", JavaCompile::class.java)
    vector.compileClasspath += sourceSets.getByName("main").compileClasspath +
        files(compileMain.flatMap { it.destinationDirectory }).builtBy(compileMain)
    tasks.named(vector.compileJavaTaskName, JavaCompile::class.java).configure {
        options.release.unset()
        sourceCompatibility = "17"
        targetCompatibility = "17"
        options.compilerArgs.add("--add-modules=jdk.incubator.vector")
    }
    tasks.named("jar", Jar::class.java).configure { from(vector.output) }
    sourceSets.getByName("test").runtimeClasspath += vector.output
    return vector
}
