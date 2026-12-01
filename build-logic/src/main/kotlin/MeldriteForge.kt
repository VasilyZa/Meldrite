import java.io.File
import java.lang.reflect.InvocationTargetException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.ModuleVersionIdentifier
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty

private const val MELDRITE_FORGE_GRADLE_VERSION = "7.0.41"
private const val MELDRITE_MAVENIZER_VERSION = "0.5.21"
private const val MELDRITE_FORGE_VERSION = "47.4.29"

/**
 * Shares a Target-local Mavenizer repository and one explicit AT file between Forge projects.
 * Call after applying ForgeGradle, before declaring Mavenizer repositories or Minecraft dependencies.
 * Both projects must pass the same AT file, resolved by the caller (for example, rootProject.file(...)).
 * Mavenizer applies ATs after mapping the dependency, so `official` mappings require Mojmap AT names.
 * Its generated development JARs and mappings are normalized before Gradle resolves and verifies them.
 */
fun Project.configureMeldriteForgeMavenizer(target: MeldriteTarget, accessTransformer: File) {
    require(target.loader == "forge") { "Mavenizer isolation requires a Forge Target (received ${target.id})" }
    check(plugins.hasPlugin("net.minecraftforge.gradle")) {
        "Apply net.minecraftforge.gradle before configuring Mavenizer in $path"
    }

    // FG's published JAR has no Implementation-Version. Check the resolved plugin module instead.
    val forgeGradleVersion = buildscript.configurations.getByName("classpath").incoming.resolutionResult
        .allComponents.mapNotNull { it.id as? ModuleComponentIdentifier }
        .singleOrNull { it.group == "net.minecraftforge" && it.module == "forgegradle" }?.version
    check(forgeGradleVersion == MELDRITE_FORGE_GRADLE_VERSION) {
        "Mavenizer isolation in $path requires ForgeGradle $MELDRITE_FORGE_GRADLE_VERSION " +
            "on this project's plugin classpath (resolved $forgeGradleVersion). Re-audit its internal API before upgrading."
    }

    val atFile = accessTransformer.canonicalFile
    require(atFile.isFile && atFile.canRead()) { "Mavenizer AT file in $path must exist and be readable ($atFile)" }

    val minecraft = extensions.getByName("minecraft")
    val output = minecraft.forgeGradleProperty("getMavenizerOutput") as? DirectoryProperty
        ?: throw GradleException(
            "ForgeGradle $MELDRITE_FORGE_GRADLE_VERSION getMavenizerOutput() must return DirectoryProperty"
        )
    val transformers = minecraft.forgeGradleProperty("getAccessTransformers") as? ConfigurableFileCollection
        ?: throw GradleException(
            "ForgeGradle $MELDRITE_FORGE_GRADLE_VERSION getAccessTransformers() must return ConfigurableFileCollection"
        )

    // A shared repository is safe only when its projects use the same AT input.
    synchronized(rootProject) {
        val extra = rootProject.extensions.extraProperties
        val key = "meldrite.forge.mavenizer.${target.id}.access-transformer"
        check(!extra.has(key) || extra[key] == atFile) {
            "Target ${target.id} must share one Mavenizer AT file (registered ${extra[key]}, requested $atFile in $path)"
        }

        try {
            output.set(rootProject.layout.projectDirectory.dir(".gradle/meldrite/mavenizer/${target.id}/repo"))
            transformers.setFrom(atFile)
            output.disallowChanges()
            transformers.disallowChanges()
        } catch (problem: IllegalStateException) {
            throw GradleException(
                "Cannot configure Mavenizer isolation in $path. Call configureMeldriteForgeMavenizer before " +
                    "declaring Minecraft dependencies or resolving configurations.",
                problem
            )
        }
        extra[key] = atFile
    }

    checkMeldriteMavenizerVersion()
}

/** Install before passing the dependency to Gradle. FG resolves it in its own afterEvaluate callback. */
fun Project.configureMeldriteForgeDependency(target: MeldriteTarget, dependency: Any) {
    val minecraft = extensions.getByName("minecraft")
    val output = minecraft.forgeGradleProperty("getMavenizerOutput") as DirectoryProperty
    configureReproducibleMavenizer(dependency, output.get().asFile, target)
}

private fun Project.checkMeldriteMavenizerVersion() {
    val loader = plugins.getPlugin("net.minecraftforge.gradle").javaClass.classLoader
    // The plugin ID resolves to FG's generated entry point, which applies the actual implementation by class.
    val pluginType = loader.loadClass("net.minecraftforge.gradle.internal.ForgeGradlePlugin")
    val plugin = plugins.firstOrNull { pluginType.isInstance(it) }
        ?: throw GradleException("ForgeGradle $MELDRITE_FORGE_GRADLE_VERSION implementation was not applied")
    val tools = loader.loadClass("net.minecraftforge.gradle.internal.Tools")
    val field = tools.getDeclaredField("MAVENIZER")
    check(field.trySetAccessible()) { "Cannot inspect ForgeGradle Mavenizer tool" }
    val getTool = pluginType.getMethod("getTool", field.type)
    check(getTool.trySetAccessible()) { "Cannot inspect ForgeGradle Mavenizer tool configuration" }
    val tool = getTool.invoke(plugin, field.get(null))
    val module = tool.forgeGradleProperty("getModule") as ModuleVersionIdentifier
    check(module.group == "net.minecraftforge" && module.name == "minecraft-mavenizer" &&
        module.version == MELDRITE_MAVENIZER_VERSION) {
        "Reproducible Forge artifacts require Minecraft Mavenizer $MELDRITE_MAVENIZER_VERSION (resolved $module)"
    }
}

private fun Project.configureReproducibleMavenizer(instance: Any, repository: File, target: MeldriteTarget) {
    // Every public dependency/mapping provider passes through this property in FG 7.0.41.
    // Wrap the original invocation so publication finishes before Gradle sees any generated artifact.
    try {
        val type = instance.javaClass
        val field = type.getDeclaredField("invoke")
        val invocation = type.getDeclaredMethod("invoke")
        val result = type.getDeclaredField("map")
        check(field.trySetAccessible() && invocation.trySetAccessible() && result.trySetAccessible()) {
            "Cannot install reproducible Mavenizer publication in $path"
        }
        check(result.get(instance) == null) {
            "Mavenizer was already invoked in $path. Configure it before resolving Minecraft dependencies."
        }
        @Suppress("UNCHECKED_CAST")
        val property = field.get(instance) as MapProperty<String, String>
        property.set(providers.provider {
            synchronized(rootProject) {
                val lock = repository.parentFile.resolve("publication.lock")
                lock.parentFile.mkdirs()
                FileChannel.open(lock.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
                    channel.lock().use {
                        @Suppress("UNCHECKED_CAST")
                        val data = try {
                            invocation.invoke(instance) as Map<String, String>
                        } catch (problem: InvocationTargetException) {
                            throw GradleException("Mavenizer generation failed in $path", problem.targetException)
                        }
                        check(data["mc.version"] == target.minecraftVersion &&
                            data["mappings.channel"] == "official" && data["mappings.version"] == target.minecraftVersion) {
                            "Reproducible Mavenizer publication in $path requires official ${target.minecraftVersion} mappings"
                        }
                        normalizeMeldriteForgeArtifacts(
                            repository, target.minecraftVersion, data.getValue("mcp.version"), MELDRITE_FORGE_VERSION
                        )
                        data
                    }
                }
            }
        })
        property.finalizeValueOnRead()
    } catch (problem: ReflectiveOperationException) {
        throw GradleException(
            "Cannot wrap ForgeGradle $MELDRITE_FORGE_GRADLE_VERSION Mavenizer publication in $path. " +
                "Re-audit its invocation provider before upgrading.",
            problem
        )
    }
}

// FG 7.0.41 exposes mavenizerOutput only on its package-private implementation.
private fun Any.forgeGradleProperty(getterName: String): Any? {
    try {
        val getter = javaClass.getMethod(getterName)
        check(getter.trySetAccessible()) { "Access denied to ForgeGradle $MELDRITE_FORGE_GRADLE_VERSION $getterName()" }
        return getter.invoke(this)
    } catch (problem: ReflectiveOperationException) {
        throw GradleException(
            "Cannot access ForgeGradle $MELDRITE_FORGE_GRADLE_VERSION $getterName() on ${javaClass.name}. " +
                "Re-audit the Mavenizer isolation helper against the loaded plugin.",
            problem
        )
    }
}
