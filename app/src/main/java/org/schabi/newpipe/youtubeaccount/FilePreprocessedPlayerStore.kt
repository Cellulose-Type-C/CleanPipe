package org.schabi.newpipe.youtubeaccount

import java.io.File
import java.io.IOException
import org.schabi.newpipe.extractor.services.youtube.YoutubePreprocessedPlayerStore

/**
 * Keeps what the YouTube extractor makes from the JavaScript players, which takes long to make,
 * in files of a cache directory. A few megabytes for each player, of which only the latest ones
 * are kept as YouTube serves one version at a time. The system can empty a cache directory at any
 * time, which only means that it is made again.
 *
 * @param directory where the files are
 * @param keep how many players are kept
 */
class FilePreprocessedPlayerStore(
    private val directory: File,
    private val keep: Int = 2
) : YoutubePreprocessedPlayerStore {

    init {
        require(keep >= 1) { "At least one player has to be kept" }
    }

    override fun load(playerId: String): String? {
        val file = fileOf(playerId) ?: return null
        return try {
            if (file.isFile) file.readText() else null
        } catch (e: IOException) {
            null
        }
    }

    override fun save(playerId: String, preprocessedPlayer: String) {
        val file = fileOf(playerId) ?: return
        try {
            directory.mkdirs()
            // Written elsewhere first, so that a file which is being read is never half written
            val temporary = File.createTempFile(playerId, TEMPORARY_SUFFIX, directory)
            try {
                temporary.writeText(preprocessedPlayer)
                if (!temporary.renameTo(file)) {
                    // Some file systems do not replace a file by renaming
                    file.delete()
                    if (!temporary.renameTo(file)) throw IOException("Could not move $temporary")
                }
            } finally {
                temporary.delete()
            }
            prune(file)
        } catch (e: IOException) {
            // Only means that it is made again
        }
    }

    /** The file of a player, or null if its identifier could not be used safely in a name. */
    private fun fileOf(playerId: String): File? = if (ID_PATTERN.matches(playerId)) File(directory, playerId + SUFFIX) else null

    private fun prune(latest: File) {
        val files = directory.listFiles() ?: return
        files.filter { it.name.endsWith(TEMPORARY_SUFFIX) && it.lastModified() < System.currentTimeMillis() - STALE_TEMPORARY_MILLIS }
            .forEach { it.delete() }
        files.filter { it.name.endsWith(SUFFIX) && it != latest }
            .sortedByDescending { it.lastModified() }
            .drop(keep - 1)
            .forEach { it.delete() }
    }

    private companion object {
        const val SUFFIX = ".js"
        const val TEMPORARY_SUFFIX = ".tmp"
        const val STALE_TEMPORARY_MILLIS = 60 * 60 * 1000L
        val ID_PATTERN = Regex("[A-Za-z0-9_-]{1,64}")
    }
}
