package com.inotify.notes.backup

import android.content.Context
import android.net.Uri
import com.inotify.notes.data.Note
import com.inotify.notes.data.NoteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object BackupManager {
    suspend fun createInternal(context: Context, repository: NoteRepository): File =
        withContext(Dispatchers.IO) {
            val notes = repository.allForBackup()
            val root = JSONObject().put("format", "inotify-backup")
                .put("version", 1).put("createdAt", System.currentTimeMillis())
            val array = JSONArray()
            notes.forEach { n ->
                array.put(JSONObject().apply {
                    put("id", n.id); put("title", n.title); put("content", n.content)
                    put("pinned", n.pinned); put("hidden", n.hidden); put("archived", n.archived)
                    put("deletedAt", n.deletedAt ?: JSONObject.NULL); put("color", n.color)
                    put("createdAt", n.createdAt); put("updatedAt", n.updatedAt)
                })
            }
            root.put("notes", array)
            val dir = File(context.filesDir, "backups").apply { mkdirs() }
            File(dir, "iNotify-${System.currentTimeMillis()}.json").apply {
                writeText(root.toString(2))
            }
        }

    suspend fun writeToUri(context: Context, uri: Uri, repository: NoteRepository) =
        withContext(Dispatchers.IO) {
            val notes = repository.allForBackup()
            val root = JSONObject().put("format", "inotify-backup")
                .put("version", 1).put("createdAt", System.currentTimeMillis())
            val array = JSONArray()
            notes.forEach { n ->
                array.put(JSONObject().apply {
                    put("id", n.id); put("title", n.title); put("content", n.content)
                    put("pinned", n.pinned); put("hidden", n.hidden); put("archived", n.archived)
                    put("deletedAt", n.deletedAt ?: JSONObject.NULL); put("color", n.color)
                    put("createdAt", n.createdAt); put("updatedAt", n.updatedAt)
                })
            }
            root.put("notes", array)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                it.write(root.toString(2))
            } ?: error("Could not open the selected backup destination.")
        }

    fun parse(json: String): List<Note> {
        val root = JSONObject(json)
        require(root.optString("format") == "inotify-backup") { "Not an iNotify backup file." }
        val array = root.getJSONArray("notes")
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                add(Note(
                    id = o.optLong("id"), title = o.optString("title"),
                    content = o.optString("content"), pinned = o.optBoolean("pinned"),
                    hidden = o.optBoolean("hidden"), archived = o.optBoolean("archived"),
                    deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt"),
                    color = o.optLong("color"), createdAt = o.optLong("createdAt"),
                    updatedAt = o.optLong("updatedAt")
                ))
            }
        }
    }
}
