package com.emaki.data.maintenance

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import com.emaki.domain.maintenance.SafTreeStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * `DocumentsContract` implementation of [SafTreeStore] for user-picked document trees. All
 * document operations go through the ContentResolver; failures are reported as null/false so the
 * migration can roll back its own partial writes. Uri permission persistence is handled by the
 * caller that received the tree grant (feature:settings route).
 */
class AndroidSafTreeStore(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SafTreeStore {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    override suspend fun ensureDirectory(treeUri: String, displayName: String): String? =
        withContext(ioDispatcher) {
            runCatching {
                val tree = treeUri.toUri()
                val treeDocumentId = DocumentsContract.getTreeDocumentId(tree)
                findChildDocumentUri(tree, treeDocumentId, displayName, directoryOnly = true)?.toString()
                    ?: DocumentsContract.createDocument(
                        resolver,
                        DocumentsContract.buildDocumentUriUsingTree(tree, treeDocumentId),
                        Document.MIME_TYPE_DIR,
                        displayName,
                    )?.toString()
            }.getOrNull()
        }

    override suspend fun writeFile(
        directoryUri: String,
        displayName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Boolean = withContext(ioDispatcher) {
        runCatching {
            val directory = directoryUri.toUri()
            val authority = directory.authority ?: return@runCatching false
            val tree = DocumentsContract.buildTreeDocumentUri(
                authority,
                DocumentsContract.getTreeDocumentId(directory),
            )
            val parentDocumentId = DocumentsContract.getDocumentId(directory)
            findChildDocumentUri(tree, parentDocumentId, displayName)?.let { existing ->
                runCatching { DocumentsContract.deleteDocument(resolver, existing) }
            }
            val created = DocumentsContract.createDocument(resolver, directory, mimeType, displayName)
                ?: return@runCatching false
            val stream = resolver.openOutputStream(created, "w")
            if (stream == null) {
                runCatching { DocumentsContract.deleteDocument(resolver, created) }
                return@runCatching false
            }
            stream.use { output ->
                output.write(bytes)
                output.flush()
            }
            true
        }.getOrDefault(false)
    }

    override suspend fun readFile(directoryUri: String, displayName: String): ByteArray? =
        withContext(ioDispatcher) {
            runCatching {
                val directory = directoryUri.toUri()
                val authority = directory.authority ?: return@runCatching null
                val tree = DocumentsContract.buildTreeDocumentUri(
                    authority,
                    DocumentsContract.getTreeDocumentId(directory),
                )
                val child = findChildDocumentUri(
                    tree,
                    DocumentsContract.getDocumentId(directory),
                    displayName,
                ) ?: return@runCatching null
                resolver.openInputStream(child)?.use { input -> input.readBytes() }
            }.getOrNull()
        }

    override suspend fun deleteDirectory(directoryUri: String): Boolean =
        withContext(ioDispatcher) {
            runCatching {
                val directory = directoryUri.toUri()
                val authority = directory.authority ?: return@runCatching false
                val treeId = DocumentsContract.getTreeDocumentId(directory)
                deleteChildren(authority, treeId, DocumentsContract.getDocumentId(directory))
                DocumentsContract.deleteDocument(resolver, directory)
            }.getOrDefault(false)
        }

    private fun findChildDocumentUri(
        tree: Uri,
        parentDocumentId: String,
        displayName: String,
        directoryOnly: Boolean = false,
    ): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocumentId)
        val projection = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
        )
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val docId = cursor.getString(0)
                val name = cursor.getString(1)
                val mime = cursor.getString(2)
                if (name == displayName && (!directoryOnly || mime == Document.MIME_TYPE_DIR)) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, docId)
                }
            }
        }
        return null
    }

    private fun deleteChildren(authority: String, treeId: String, parentDocumentId: String) {
        val tree = DocumentsContract.buildTreeDocumentUri(authority, treeId)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocumentId)
        val entries = mutableListOf<Pair<String, String>>()
        resolver.query(
            childrenUri,
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                entries += cursor.getString(0) to cursor.getString(1)
            }
        }
        entries.forEach { (docId, mime) ->
            if (mime == Document.MIME_TYPE_DIR) deleteChildren(authority, treeId, docId)
            val childUri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
            runCatching { DocumentsContract.deleteDocument(resolver, childUri) }
        }
    }
}
