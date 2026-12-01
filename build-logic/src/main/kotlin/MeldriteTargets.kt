import org.gradle.api.Project

/** Target projects use their registered identity even when compiling both versions for an audit. */
data class MeldriteTarget(val id: String, private val entry: Map<String, Any>) {
    val minecraftVersion: String get() = entry.getValue("minecraftVersion") as String
    val loader: String get() = entry.getValue("loader") as String
    val profile: String get() = entry.getValue("profile") as String
    val javaFeature: Int get() = entry.getValue("javaFeature") as Int
    val versionDirectory: String get() = entry.getValue("versionDirectory") as String
    val sharedNativeDirectory: String? get() = entry["sharedNativeDirectory"] as? String
    val bridgeProject: String get() = entry.getValue("bridgeProject") as String
    val bootstrapProject: String get() = entry.getValue("bootstrapProject") as String
    val distributionProject: String get() = entry.getValue("distributionProject") as String
    val adapterProject: String get() = entry.getValue("adapterProject") as String
    val distributionId: String get() = "mc-$id"
}

@Suppress("UNCHECKED_CAST")
val Project.meldriteTargets: Map<String, MeldriteTarget>
    get() = (rootProject.extraValue("meldrite.targets") as Map<String, Map<String, Any>>)
        .mapValues { (id, entry) -> MeldriteTarget(id, entry) }

val Project.selectedMeldriteTarget: MeldriteTarget
    get() = meldriteTargets.getValue(rootProject.extraValue("meldrite.selected-target") as String)

@Suppress("UNCHECKED_CAST")
val Project.ownedMeldriteTarget: MeldriteTarget?
    get() = (rootProject.extraValue("meldrite.target-by-project") as Map<String, String>)[path]?.let(meldriteTargets::getValue)

@Suppress("UNCHECKED_CAST")
val Project.adapterMinecraftVersion: String?
    get() = (rootProject.extraValue("meldrite.adapter-minecraft") as Map<String, String>)[path]

private fun Project.extraValue(key: String): Any? = extensions.extraProperties[key]
