package dev.kosuke.kitbag.support

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * FileProvider-backed export sharing and Storage Access Framework stream helpers.
 */
object ShareHelper {
    private const val EXPORTS_DIR_NAME = "exports"
    private const val MAX_FILENAME_BYTES = 200
    private const val MAX_EXTENSION_BYTES = 32
    private val INVALID_FILENAME_CHARS = Regex("""[/\\:\u0000-\u001F\u007F]""")

    fun exportsDir(context: Context): File =
        File(context.cacheDir, EXPORTS_DIR_NAME).apply { mkdirs() }

    /**
     * Strips path separators, traversal segments, and control characters from a proposed filename,
     * capping the resulting UTF-8 byte length while preserving any short extension.
     */
    fun sanitizeFileName(rawName: String, fallback: String = "export"): String {
        val tail = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
        val cleaned = tail
            .replace("..", "")
            .replace(INVALID_FILENAME_CHARS, "-")
            .trimStart('.')
            .trim()
        if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") {
            return fallback
        }
        val dotIndex = cleaned.lastIndexOf('.')
        val bounded = if (dotIndex > 0 && dotIndex < cleaned.length - 1) {
            val stem = cleaned.substring(0, dotIndex)
            val extWithDot = cleaned.substring(dotIndex)
            val extBytes = extWithDot.toByteArray(Charsets.UTF_8).size
            if (extBytes <= MAX_EXTENSION_BYTES) {
                val maxStemBytes = (MAX_FILENAME_BYTES - extBytes).coerceAtLeast(1)
                val truncatedStem = truncateUtf8ToMaxBytes(stem, maxStemBytes)
                if (truncatedStem.isEmpty()) fallback else truncatedStem + extWithDot
            } else {
                truncateUtf8ToMaxBytes(cleaned, MAX_FILENAME_BYTES)
            }
        } else {
            truncateUtf8ToMaxBytes(cleaned, MAX_FILENAME_BYTES)
        }
        return if (bounded.isEmpty() || bounded == "." || bounded == "..") fallback else bounded
    }

    private fun truncateUtf8ToMaxBytes(text: String, maxBytes: Int): String {
        if (text.toByteArray(Charsets.UTF_8).size <= maxBytes) return text
        val builder = StringBuilder(text.length)
        var usedBytes = 0
        var i = 0
        while (i < text.length) {
            val codePoint = Character.codePointAt(text, i)
            val charCount = Character.charCount(codePoint)
            val piece = text.substring(i, i + charCount)
            val pieceBytes = piece.toByteArray(Charsets.UTF_8).size
            if (usedBytes + pieceBytes > maxBytes) break
            builder.append(piece)
            usedBytes += pieceBytes
            i += charCount
        }
        return builder.toString()
    }

    fun writeExportFile(context: Context, fileName: String, bytes: ByteArray): File =
        writeExportFile(context, fileName) { out ->
            out.write(bytes)
        }

    fun writeExportFile(
        context: Context,
        fileName: String,
        fallbackName: String = "export",
        writer: (OutputStream) -> Unit,
    ): File {
        val dir = exportsDir(context)
        val safeName = sanitizeFileName(fileName, fallback = fallbackName)
        val target = File(dir, safeName)
        val canonicalDir = dir.canonicalFile
        val canonicalTarget = target.canonicalFile
        require(canonicalTarget.path.startsWith(canonicalDir.path + File.separator)) {
            "Unsafe export path: $fileName"
        }
        FileOutputStream(canonicalTarget).use { out ->
            writer(out)
            out.flush()
        }
        return canonicalTarget
    }

    fun uriForExport(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String? = null,
    ): Boolean {
        val uri = uriForExport(context, file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun readUriBytes(context: Context, uri: Uri): ByteArray? =
        withUriInputStream(context, uri) { it.readBytes() }

    inline fun <T> withUriInputStream(
        context: Context,
        uri: Uri,
        block: (InputStream) -> T,
    ): T? = try {
        context.contentResolver.openInputStream(uri)?.use(block)
    } catch (_: Exception) {
        null
    }

    fun writeUriBytes(context: Context, uri: Uri, bytes: ByteArray): Boolean =
        writeUriStream(context, uri) { out ->
            out.write(bytes)
        }

    fun writeUriStream(
        context: Context,
        uri: Uri,
        writer: (OutputStream) -> Unit,
    ): Boolean = try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            writer(out)
            out.flush()
            true
        } ?: false
        } catch (_: Exception) {
        false
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
