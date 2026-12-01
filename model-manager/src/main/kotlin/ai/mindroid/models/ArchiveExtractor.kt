package ai.mindroid.models

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

/** Unzips model archives safely. */
object ArchiveExtractor {

    /**
     * Extracts [zip] into [destination].
     *
     * @param stripTopLevel drop the archive's single top folder, so files land directly in [destination].
     * @throws IOException for any entry that would escape [destination] ("zip slip").
     */
    fun extract(zip: File, destination: File, stripTopLevel: Boolean) {
        destination.mkdirs()
        val root = destination.canonicalFile
        ZipInputStream(BufferedInputStream(FileInputStream(zip))).use { input ->
            var entry = input.nextEntry
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                val relative = if (stripTopLevel) name.substringAfter('/', missingDelimiterValue = "") else name
                if (relative.isNotEmpty()) {
                    val output = File(root, relative).canonicalFile
                    if (!output.path.startsWith(root.path + File.separator)) {
                        throw IOException("Blocked unsafe archive entry: $name")
                    }
                    if (entry.isDirectory) {
                        output.mkdirs()
                    } else {
                        output.parentFile?.mkdirs()
                        FileOutputStream(output).use { input.copyTo(it) }
                    }
                }
                input.closeEntry()
                entry = input.nextEntry
            }
        }
    }
}
