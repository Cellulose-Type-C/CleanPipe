package org.cleanpipe.app.streams.io

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME
import android.provider.DocumentsContract.Root.COLUMN_DOCUMENT_ID
import android.system.Os
import android.system.StructStatVfs
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

class StoredDirectoryHelper
@Throws(IOException::class)
constructor(
    context: Context,
    path: Uri,
    val tag: String?
) {
    private var ioTree: Path? = null
    private var docTree: DocumentFile? = null
    private var context: Context? = null

    init {
        if (ContentResolver.SCHEME_FILE.equals(path.scheme, ignoreCase = true)) {
            ioTree = Paths.get(URI.create(path.toString()))
        } else {
            this.context = context
            try {
                context.contentResolver.takePersistableUriPermission(path, PERMISSION_FLAGS)
            } catch (e: Exception) {
                throw IOException(e)
            }

            docTree = DocumentFile.fromTreeUri(context, path)
                ?: throw IOException("Failed to create the tree from Uri")
        }
    }

    fun createFile(filename: String, mime: String): StoredFileHelper? {
        return createFile(filename, mime, safe = false)
    }

    fun createUniqueFile(name: String, mime: String): StoredFileHelper? {
        val matches = mutableListOf<String>()
        val filename = splitFilename(name)
        val lcFileName = filename[0].lowercase()

        val tree = docTree
        if (tree == null) {
            val ioDir = ioTree!!
            try {
                Files.list(ioDir).use { stream ->
                    stream.map { it.fileName.toString().lowercase() }
                        .filter { it.startsWith(lcFileName) }
                        .forEach { matches.add(it) }
                }
            } catch (e: IOException) {
                Log.e(TAG, "Exception while traversing $ioDir", e)
            }
        } else {
            val docTreeChildren = DocumentsContract.buildChildDocumentsUriUsingTree(
                tree.uri,
                DocumentsContract.getDocumentId(tree.uri)
            )
            val projection = arrayOf(COLUMN_DISPLAY_NAME)
            val selection = "(LOWER($COLUMN_DISPLAY_NAME) LIKE ?%"
            val cr = context!!.contentResolver

            cr.query(docTreeChildren, projection, selection, arrayOf(lcFileName), null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    addIfStartWith(matches, lcFileName, cursor.getString(0))
                }
            }
        }

        if (matches.isEmpty()) {
            return createFile(name, mime, safe = true)
        }

        // check if the filename is in use
        var lcName: String? = name.lowercase()
        for (testName in matches) {
            if (testName == lcName) {
                lcName = null
                break
            }
        }

        // create file if filename not in use
        if (lcName != null) {
            return createFile(name, mime, safe = true)
        }

        matches.sort()

        for (i in 1 until 1000) {
            if (matches.binarySearch(makeFileName(lcFileName, i, filename[1])) < 0) {
                return createFile(makeFileName(filename[0], i, filename[1]), mime, safe = true)
            }
        }

        return createFile("${System.currentTimeMillis()}${filename[1]}", mime, safe = false)
    }

    private fun createFile(filename: String, mime: String, safe: Boolean): StoredFileHelper? {
        val storage = try {
            val tree = docTree
            if (tree == null) {
                StoredFileHelper(ioTree!!, filename, mime)
            } else {
                StoredFileHelper(context, tree, filename, mime, safe)
            }
        } catch (_: IOException) {
            return null
        }

        storage.tag = tag
        return storage
    }

    val uri: Uri
        get() = docTree?.uri ?: Uri.fromFile(ioTree!!.toFile())

    fun exists(): Boolean {
        return docTree?.exists() ?: Files.exists(ioTree!!)
    }

    /**
     * Indicates whether it's using the `java.io` API.
     */
    val isDirect: Boolean
        get() = docTree == null

    /**
     * Get free memory of the storage partition this directory belongs to, or [Long.MAX_VALUE] on error.
     */
    val freeStorageSpace: Long
        get() = try {
            val stat: StructStatVfs = if (ioTree != null) {
                Os.statvfs(ioTree.toString())
            } else {
                val pfd = context!!.contentResolver.openFileDescriptor(uri, "r")
                    ?: return Long.MAX_VALUE
                pfd.use { Os.fstatvfs(it.fileDescriptor) }
            }
            stat.f_bavail * stat.f_frsize
        } catch (e: Throwable) {
            Log.e(TAG, "Could not get free storage space", e)
            Long.MAX_VALUE
        }

    fun mkdirs(): Boolean {
        val tree = docTree
        if (tree == null) {
            val ioDir = ioTree!!
            try {
                Files.createDirectories(ioDir)
            } catch (e: IOException) {
                Log.e(TAG, "Error while creating directories at $ioDir", e)
            }
            return Files.exists(ioDir)
        }

        if (tree.exists()) {
            return true
        }

        try {
            var parent: DocumentFile?
            var child = tree.name
            while (true) {
                parent = tree.parentFile
                if (parent == null || child == null) {
                    break
                }
                if (parent.exists()) {
                    return true
                }
                parent.createDirectory(child)
                child = parent.name
            }
        } catch (_: Exception) {
            // no more parent directories or unsupported by the storage provider
        }

        return false
    }

    fun findFile(filename: String): Uri? {
        val tree = docTree
        if (tree == null) {
            if (filename.isBlank() ||
                filename == "." ||
                filename == ".." ||
                filename.contains('/') ||
                filename.contains('\\') ||
                filename.contains('\u0000')
            ) {
                return null
            }
            val baseDir = ioTree!!.toAbsolutePath().normalize()
            val res = baseDir.resolve(filename).normalize()
            if (res.parent != baseDir) {
                return null
            }
            return if (Files.exists(res)) Uri.fromFile(res.toFile()) else null
        }

        return findFileSAFHelper(context, tree, filename)?.uri
    }

    fun canWrite(): Boolean {
        return docTree?.canWrite() ?: Files.isWritable(ioTree!!)
    }

    val isInvalidSafStorage: Boolean
        get() = docTree != null && docTree?.name == null

    override fun toString(): String {
        return uri.toString()
    }

    companion object {
        private val TAG = StoredDirectoryHelper::class.java.simpleName
        const val PERMISSION_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        private fun addIfStartWith(list: MutableList<String>, base: String, str: String?) {
            if (str.isNullOrEmpty()) {
                return
            }
            val lowerStr = str.lowercase()
            if (lowerStr.startsWith(base)) {
                list.add(lowerStr)
            }
        }

        private fun splitFilename(filename: String): Array<String> {
            val dotIndex = filename.lastIndexOf('.')
            if (dotIndex < 0 || dotIndex == filename.length - 1) {
                return arrayOf(filename, "")
            }
            return arrayOf(filename.substring(0, dotIndex), filename.substring(dotIndex))
        }

        private fun makeFileName(name: String, idx: Int, ext: String): String {
            return "$name($idx)$ext"
        }

        @JvmStatic
        internal fun findFileSAFHelper(
            context: Context?,
            tree: DocumentFile,
            filename: String
        ): DocumentFile? {
            if (context == null) {
                return tree.findFile(filename)
            }

            if (!tree.canRead()) {
                return null
            }

            val nameCol = 0
            val documentIdCol = 1
            val selection = "$COLUMN_DISPLAY_NAME = ?"

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                tree.uri,
                DocumentsContract.getDocumentId(tree.uri)
            )
            val projection = arrayOf(COLUMN_DISPLAY_NAME, COLUMN_DOCUMENT_ID)
            val contentResolver = context.contentResolver
            val lowerFilename = filename.lowercase()

            contentResolver.query(childrenUri, projection, selection, arrayOf(lowerFilename), null)
                ?.use { cursor ->
                    while (cursor.moveToNext()) {
                        if (cursor.isNull(nameCol) ||
                            !cursor.getString(nameCol).lowercase().startsWith(lowerFilename)
                        ) {
                            continue
                        }
                        return DocumentFile.fromSingleUri(
                            context,
                            DocumentsContract.buildDocumentUriUsingTree(
                                tree.uri,
                                cursor.getString(documentIdCol)
                            )
                        )
                    }
                }

            return null
        }

        @JvmStatic
        fun getPicker(@Suppress("UNUSED_PARAMETER") ctx: Context): Intent {
            return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .putExtra("android.content.extra.SHOW_ADVANCED", true)
                .addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or PERMISSION_FLAGS)
        }
    }
}
