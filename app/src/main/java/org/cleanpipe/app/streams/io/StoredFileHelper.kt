package org.cleanpipe.app.streams.io

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException
import java.io.Serializable
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.cleanpipe.app.MainActivity.Companion.DEBUG

class StoredFileHelper : Serializable {
    @Transient
    private var docFile: DocumentFile? = null

    @Transient
    private var docTree: DocumentFile? = null

    @Transient
    private var ioPath: Path? = null

    @Transient
    private var context: Context? = null

    private var source: String? = null
    private var sourceTree: String? = null

    var tag: String? = null
        internal set

    private var srcName: String? = null
    private var srcType: String? = null

    constructor(context: Context, uri: Uri, mime: String?) {
        if (ContentResolver.SCHEME_FILE.equals(uri.scheme, ignoreCase = true)) {
            val ioFile = File(uri.path ?: uri.toString())
            ioPath = ioFile.toPath()
            source = Uri.fromFile(ioFile).toString()
        } else {
            docFile = DocumentFile.fromSingleUri(context, uri)
            source = uri.toString()
        }

        this.context = context
        this.srcType = mime
    }

    constructor(parent: Uri?, filename: String?, mime: String?, tag: String?) {
        this.source = null // this instance will be "invalid"; see invalidate()/isInvalid
        this.srcName = filename
        this.srcType = mime ?: DEFAULT_MIME
        if (parent != null) {
            this.sourceTree = parent.toString()
        }
        this.tag = tag
    }

    internal constructor(
        context: Context?,
        tree: DocumentFile,
        filename: String,
        mime: String,
        safe: Boolean
    ) {
        this.docTree = tree
        this.context = context

        val res = if (safe) {
            tree.createFile(mime, filename) ?: throw IOException("Cannot create the file")
        } else {
            createSAF(context, mime, filename)
        }

        this.docFile = res
        this.source = res.uri.toString()
        this.sourceTree = tree.uri.toString()
        this.srcName = res.name
        this.srcType = res.type
    }

    internal constructor(location: Path, filename: String, mime: String) {
        if (filename.isBlank() ||
            filename == "." ||
            filename == ".." ||
            filename.contains('/') ||
            filename.contains('\\') ||
            filename.contains('\u0000')
        ) {
            throw IOException("Invalid filename")
        }
        val baseDir = location.toAbsolutePath().normalize()
        val resolved = baseDir.resolve(filename).normalize()
        if (resolved.parent != baseDir) {
            throw IOException("Filename escapes target directory")
        }
        Files.deleteIfExists(resolved)
        Files.createFile(resolved)

        ioPath = resolved
        source = Uri.fromFile(resolved.toFile()).toString()
        sourceTree = Uri.fromFile(baseDir.toFile()).toString()
        srcName = resolved.fileName.toString()
        srcType = mime
    }

    @Throws(IOException::class)
    constructor(context: Context, parent: Uri?, path: Uri, tag: String?) {
        this.tag = tag
        this.source = path.toString()

        if (path.scheme == null || path.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
            this.ioPath = Paths.get(URI.create(this.source!!))
        } else {
            val file = DocumentFile.fromSingleUri(context, path)
                ?: throw IOException("SAF not available")
            this.context = context

            if (file.name == null) {
                this.source = null
                return
            } else {
                this.docFile = file
                takePermissionSAF()
            }
        }

        if (parent != null) {
            if (ContentResolver.SCHEME_FILE != parent.scheme) {
                this.docTree = DocumentFile.fromTreeUri(context, parent)
            }
            this.sourceTree = parent.toString()
        }

        this.srcName = name
        this.srcType = type
    }

    val stream: SharpStream
        @Throws(IOException::class)
        get() {
            assertValid()
            val file = docFile
            return if (file == null) {
                FileStream(ioPath!!.toFile())
            } else {
                FileStreamSAF(context!!.contentResolver, file.uri)
            }
        }

    @Throws(IOException::class)
    fun openAndTruncateStream(): SharpStream {
        val sharpStream = stream
        try {
            sharpStream.setLength(0)
        } catch (e: Throwable) {
            sharpStream.close()
            throw e
        }
        return sharpStream
    }

    val isDirect: Boolean
        get() {
            assertValid()
            return docFile == null
        }

    val isInvalid: Boolean
        get() = source == null

    val uri: Uri
        get() {
            assertValid()
            return docFile?.uri ?: Uri.fromFile(ioPath!!.toFile())
        }

    val parentUri: Uri?
        get() {
            assertValid()
            return sourceTree?.let(Uri::parse)
        }

    @Throws(IOException::class)
    fun truncate() {
        assertValid()
        stream.use { fs ->
            fs.setLength(0)
        }
    }

    fun delete(): Boolean {
        if (source == null) {
            return true
        }
        val file = docFile
        if (file == null) {
            return try {
                Files.deleteIfExists(ioPath!!)
            } catch (e: IOException) {
                Log.e(TAG, "Exception while deleting $ioPath", e)
                false
            }
        }

        val res = file.delete()
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context?.contentResolver?.releasePersistableUriPermission(file.uri, flags)
        } catch (_: Exception) {
            // nothing to do
        }
        return res
    }

    fun length(): Long {
        assertValid()
        val file = docFile
        return if (file == null) {
            try {
                Files.size(ioPath!!)
            } catch (e: IOException) {
                Log.e(TAG, "Exception while getting the size of $ioPath", e)
                0
            }
        } else {
            file.length()
        }
    }

    fun canWrite(): Boolean {
        if (source == null) {
            return false
        }
        return docFile?.canWrite() ?: Files.isWritable(ioPath!!)
    }

    val name: String?
        get() {
            if (source == null) {
                return srcName
            }
            val file = docFile ?: return ioPath!!.fileName.toString()
            return file.name ?: srcName
        }

    val type: String?
        get() {
            if (source == null || docFile == null) {
                return srcType
            }
            return docFile?.type ?: srcType
        }

    fun existsAsFile(): Boolean {
        if (source == null || (docFile == null && ioPath == null)) {
            if (DEBUG) {
                Log.d(
                    TAG,
                    "existsAsFile called but something is null: source = [" +
                        (source ?: "null => storage is invalid") +
                        "], docFile = [$docFile], ioPath = [$ioPath]"
                )
            }
            return false
        }

        val file = docFile
        return if (file == null) {
            Files.isRegularFile(ioPath!!)
        } else {
            file.exists() && file.isFile
        }
    }

    fun create(): Boolean {
        assertValid()
        val result: Boolean
        val file = docFile
        val tree = docTree

        if (file == null) {
            try {
                Files.createFile(ioPath!!)
                result = true
            } catch (e: IOException) {
                Log.e(TAG, "Exception while creating $ioPath", e)
                return false
            }
        } else if (tree == null) {
            result = false
        } else {
            if (!tree.canRead() || !tree.canWrite()) {
                return false
            }
            try {
                val created = createSAF(context, srcType, srcName ?: "")
                docFile = created
                if (created.name == null) {
                    return false
                }
                result = true
            } catch (_: IOException) {
                return false
            }
        }

        if (result) {
            source = (docFile?.uri ?: Uri.fromFile(ioPath!!.toFile())).toString()
            srcName = name
            srcType = type
        }
        return result
    }

    fun invalidate() {
        if (source == null) {
            return
        }

        srcName = name
        srcType = type
        source = null
        docTree = null
        docFile = null
        ioPath = null
        context = null
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is StoredFileHelper) {
            return false
        }

        if (stringMismatch(sourceTree?.lowercase(), sourceTree?.lowercase())) {
            return false
        }

        if (this.isInvalid || other.isInvalid) {
            val myName = this.srcName ?: return false
            val otherName = other.srcName ?: return false
            val myType = this.srcType ?: return false
            val otherType = other.srcType ?: return false
            return myName.equals(otherName, ignoreCase = true) &&
                myType.equals(otherType, ignoreCase = true)
        }

        if (this.isDirect != other.isDirect) {
            return false
        }

        if (this.isDirect) {
            return this.ioPath == other.ioPath
        }

        return DocumentsContract.getDocumentId(this.docFile!!.uri)
            .equals(DocumentsContract.getDocumentId(other.docFile!!.uri), ignoreCase = true)
    }

    override fun hashCode(): Int {
        var result = source?.hashCode() ?: 0
        result = 31 * result + (sourceTree?.hashCode() ?: 0)
        result = 31 * result + (srcName?.hashCode() ?: 0)
        result = 31 * result + (srcType?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String {
        return if (source == null) {
            "[Invalid state] name=$srcName  type=$srcType  tag=$tag"
        } else {
            "sourceFile=$source  treeSource=${sourceTree ?: ""}  tag=$tag"
        }
    }

    private fun assertValid() {
        checkNotNull(source) { "In invalid state" }
    }

    @Throws(IOException::class)
    private fun takePermissionSAF() {
        val file = docFile ?: return
        try {
            context!!.contentResolver.takePersistableUriPermission(
                file.uri,
                StoredDirectoryHelper.PERMISSION_FLAGS
            )
        } catch (e: Exception) {
            if (file.name == null) {
                throw IOException(e)
            }
        }
    }

    @Throws(IOException::class)
    private fun createSAF(ctx: Context?, mime: String?, filename: String): DocumentFile {
        val tree = docTree!!
        var res = StoredDirectoryHelper.findFileSAFHelper(ctx, tree, filename)

        if (res != null && res.exists() && res.isDirectory) {
            if (!res.delete()) {
                throw IOException("Directory with the same name found but cannot delete")
            }
            res = null
        }

        if (res == null) {
            res = tree.createFile(if (srcType == null) DEFAULT_MIME else (mime ?: DEFAULT_MIME), filename)
                ?: throw IOException("Cannot create the file")
        }

        return res
    }

    private fun stringMismatch(str1: String?, str2: String?): Boolean {
        if (str1 == null && str2 == null) {
            return false
        }
        if ((str1 == null) != (str2 == null)) {
            return true
        }
        return str1 != str2
    }

    companion object {
        private val TAG = StoredFileHelper::class.java.simpleName
        private const val serialVersionUID = 0L
        const val DEFAULT_MIME = "application/octet-stream"

        @JvmStatic
        @Throws(IOException::class)
        fun deserialize(storage: StoredFileHelper, context: Context): StoredFileHelper {
            val treeUri = storage.sourceTree?.let(Uri::parse)

            if (storage.isInvalid) {
                return StoredFileHelper(treeUri, storage.srcName, storage.srcType, storage.tag)
            }

            val instance = StoredFileHelper(
                context,
                treeUri,
                Uri.parse(storage.source),
                storage.tag
            )

            // under SAF, if the target document is deleted, conserve the filename and mime
            if (instance.srcName == null) {
                instance.srcName = storage.srcName
            }
            if (instance.srcType == null) {
                instance.srcType = storage.srcType
            }

            return instance
        }

        @JvmStatic
        fun getPicker(@Suppress("UNUSED_PARAMETER") ctx: Context, mimeType: String): Intent {
            return Intent(Intent.ACTION_OPEN_DOCUMENT)
                .putExtra("android.content.extra.SHOW_ADVANCED", true)
                .setType(mimeType)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .addFlags(
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                        StoredDirectoryHelper.PERMISSION_FLAGS
                )
        }

        @JvmStatic
        fun getPicker(ctx: Context, mimeType: String, initialPath: Uri?): Intent {
            return applyInitialPathToPickerIntent(getPicker(ctx, mimeType), initialPath)
        }

        @JvmStatic
        fun getNewPicker(
            @Suppress("UNUSED_PARAMETER") ctx: Context,
            filename: String?,
            mimeType: String,
            initialPath: Uri?
        ): Intent {
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                .putExtra("android.content.extra.SHOW_ADVANCED", true)
                .setType(mimeType)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .addFlags(
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                        StoredDirectoryHelper.PERMISSION_FLAGS
                )
            if (filename != null) {
                i.putExtra(Intent.EXTRA_TITLE, filename)
            }
            return applyInitialPathToPickerIntent(i, initialPath)
        }

        private fun applyInitialPathToPickerIntent(
            intent: Intent,
            initialPath: Uri?
        ): Intent {
            if (initialPath == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                return intent
            }
            return intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialPath)
        }
    }
}
