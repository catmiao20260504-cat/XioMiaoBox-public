package com.xiomiao.box.terminal

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Point
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import com.xiomiao.box.R
import java.io.File
import java.io.FileNotFoundException

class XioDocumentsProvider : DocumentsProvider() {

    companion object {
        fun authority(ctx: Context) = ctx.packageName + ".documents"

        private val ROOT_COLUMNS = arrayOf(
            Root.COLUMN_ROOT_ID, Root.COLUMN_FLAGS, Root.COLUMN_ICON, Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_AVAILABLE_BYTES,
        )
        private val DOC_COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS, Document.COLUMN_SIZE,
        )
    }

    override fun onCreate(): Boolean = true

    private fun ctx(): Context = context!!.also { ContainerStore.ensureInit(it) }

    private class Ref(val cid: String, val home: File, val file: File, val rel: String)

    private fun resolve(docId: String): Ref {
        ctx()
        val i = docId.indexOf(':')
        if (i < 0) throw FileNotFoundException(docId)
        val cid = docId.substring(0, i)
        val rel = docId.substring(i + 1).trim('/')
        val c = ContainerStore.get(cid)
        if (c == null || !c.exposeHome) throw FileNotFoundException(docId)
        val home = ContainerStore.home(cid)
        if (rel.split('/').any { it == ".." }) throw SecurityException("bad path")
        val file = if (rel.isEmpty()) home else File(home, rel)
        val homeCanon = home.canonicalPath
        val canon = try {

            file.canonicalPath
        } catch (_: Exception) {
            throw FileNotFoundException(docId)
        }
        if (canon != homeCanon && !canon.startsWith("$homeCanon/")) throw SecurityException("outside home")
        return Ref(cid, home, file, rel)
    }

    private fun docId(r: Ref, f: File) =
        r.cid + ":" + f.relativeTo(r.home).path

    private fun mimeOf(f: File): String {
        if (f.isDirectory) return Document.MIME_TYPE_DIR
        val ext = f.extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun addRow(c: MatrixCursor, r: Ref, f: File) {
        val isDir = f.isDirectory
        var flags = Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
        flags = if (isDir) flags or Document.FLAG_DIR_SUPPORTS_CREATE else flags or Document.FLAG_SUPPORTS_WRITE
        val isRoot = f == r.home
        if (isRoot) flags = Document.FLAG_DIR_SUPPORTS_CREATE
        c.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, docId(r, f))
            add(Document.COLUMN_MIME_TYPE, mimeOf(f))
            add(Document.COLUMN_DISPLAY_NAME, if (isRoot) "root" else f.name)
            add(Document.COLUMN_LAST_MODIFIED, f.lastModified())
            add(Document.COLUMN_FLAGS, flags)
            add(Document.COLUMN_SIZE, if (isDir) null else f.length())
        }
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: ROOT_COLUMNS)
        val app = ctx()
        for (ct in ContainerStore.containers.toList().filter { it.exposeHome }) {
            val home = ContainerStore.home(ct.id)
            if (!home.isDirectory) continue
            c.newRow().apply {
                add(Root.COLUMN_ROOT_ID, ct.id)
                add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE or Root.FLAG_LOCAL_ONLY)
                add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
                add(Root.COLUMN_TITLE, app.getString(R.string.app_name))
                add(Root.COLUMN_SUMMARY, ct.name + " · /root")
                add(Root.COLUMN_DOCUMENT_ID, ct.id + ":")
                add(Root.COLUMN_AVAILABLE_BYTES, home.usableSpace)
            }
        }
        return c
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val r = resolve(documentId)
        return MatrixCursor(projection ?: DOC_COLUMNS).also { addRow(it, r, r.file) }
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val r = resolve(parentDocumentId)
        val c = MatrixCursor(projection ?: DOC_COLUMNS)
        r.file.listFiles()?.sortedBy { it.name }?.forEach { child ->

            val ok = try {
                val hc = r.home.canonicalPath
                val cc = child.canonicalPath
                cc == hc || cc.startsWith("$hc/")
            } catch (_: Exception) {
                false
            }
            if (ok && child.exists()) addRow(c, r, child)
        }
        return c
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean = try {
        val p = resolve(parentDocumentId).file.canonicalPath
        val d = resolve(documentId).file.canonicalPath
        d == p || d.startsWith("$p/")
    } catch (_: Exception) {
        false
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val r = resolve(documentId)
        return ParcelFileDescriptor.open(r.file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val r = resolve(parentDocumentId)
        val name = displayName.replace('/', '_').ifEmpty { "file" }
        var target = File(r.file, name)
        var n = 1
        while (target.exists()) target = File(r.file, "$name ($n)").also { n++ }
        if (mimeType == Document.MIME_TYPE_DIR) {
            if (!target.mkdir()) throw FileNotFoundException("mkdir failed")
        } else {
            if (!target.createNewFile()) throw FileNotFoundException("create failed")
        }
        ctx().contentResolver.notifyChange(
            android.provider.DocumentsContract.buildChildDocumentsUri(authority(ctx()), parentDocumentId), null
        )
        return docId(r, target)
    }

    override fun deleteDocument(documentId: String) {
        val r = resolve(documentId)
        if (r.file == r.home) throw SecurityException("cannot delete root")
        r.file.deleteRecursivelyNoFollow()
    }

    override fun renameDocument(documentId: String, displayName: String): String? {
        val r = resolve(documentId)
        if (r.file == r.home) throw SecurityException("cannot rename root")
        val dest = File(r.file.parentFile, displayName.replace('/', '_'))
        if (dest.exists() || !r.file.renameTo(dest)) throw FileNotFoundException("rename failed")
        return docId(r, dest)
    }

    override fun getDocumentType(documentId: String): String = mimeOf(resolve(documentId).file)
}
