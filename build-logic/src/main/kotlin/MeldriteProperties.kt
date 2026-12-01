import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Properties

fun Properties.writeMeldriteProperties(destination: File, comment: String) {
    val encoded = ByteArrayOutputStream()
    store(encoded, null)
    val entries = encoded.toString(Charsets.ISO_8859_1)
        .lineSequence()
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .sorted()
        .joinToString("\n", postfix = "\n")
    destination.writeText("#$comment\n$entries", Charsets.ISO_8859_1)
}
