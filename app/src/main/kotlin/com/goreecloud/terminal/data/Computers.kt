// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.goreecloud.terminal.ssh.Computer
import java.io.File

/** A computer that the person has saved. No password and no key is in here, only the name of the key. */
data class Saved(val id: Long, val name: String, val to: Computer, val color: Color = Color.GREEN, val key: String = "phone", val keepAlive: Boolean = true, val production: Boolean = false, val used: Long = 0) {
    init { require(name.isNotBlank() && name.length <= 60 && name.none { it < ' ' }) { "a computer needs a name of up to 60 letters" } }
    enum class Color { GREEN, RED, BLUE, YELLOW, VIOLET, GREY }
}

/** The list of computers. It stays on this device and is in no backup. Not for the main thread. */
class Computers(context: Context, file: String = "computers.db") : AutoCloseable {
    private val db = object : SQLiteOpenHelper(context, File(context.noBackupFilesDir, file).path, null, VERSION) {
        override fun onConfigure(d: SQLiteDatabase) { d.setForeignKeyConstraintsEnabled(true) }
        override fun onCreate(d: SQLiteDatabase) = d.execSQL("""
            CREATE TABLE computer (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, host TEXT NOT NULL, port INTEGER NOT NULL, user TEXT NOT NULL, color TEXT NOT NULL,
            key TEXT NOT NULL, keep_alive INTEGER NOT NULL, production INTEGER NOT NULL, used INTEGER NOT NULL)""".trimIndent())
        // Each new version gets its step here. Nothing is ever thrown away to make an update easier.
        override fun onUpgrade(d: SQLiteDatabase, from: Int, to: Int) = error("there is no step from version $from to $to")
    }
    /** The last used first, then by name. */
    fun all(): List<Saved> = db.readableDatabase.rawQuery("SELECT id, name, host, port, user, color, key, keep_alive, production, used FROM computer ORDER BY used DESC, name COLLATE NOCASE", null).use { c -> buildList { while (c.moveToNext()) add(read(c)) } }
    fun find(id: Long): Saved? = all().find { it.id == id }
    /** Saves a new computer (id 0) or a changed one, and gives it back with its number. */
    fun save(s: Saved): Saved {
        val v = ContentValues().apply {
            put("name", s.name.trim()); put("host", s.to.host); put("port", s.to.port); put("user", s.to.user); put("color", s.color.name); put("key", s.key)
            put("keep_alive", s.keepAlive); put("production", s.production); put("used", s.used)
        }
        if (s.id == 0L) return s.copy(id = db.writableDatabase.insertOrThrow("computer", null, v), name = s.name.trim())
        check(db.writableDatabase.update("computer", v, "id = ?", arrayOf(s.id.toString())) == 1) { "this computer is no longer in the list" }
        return s.copy(name = s.name.trim())
    }
    /** Remembers that it was used just now, without touching anything else. */
    fun used(id: Long, at: Long) { db.writableDatabase.update("computer", ContentValues().apply { put("used", at) }, "id = ?", arrayOf(id.toString())) }
    fun forget(id: Long) { db.writableDatabase.delete("computer", "id = ?", arrayOf(id.toString())) }
    override fun close() = db.close()

    private fun read(c: Cursor) = Saved(c.getLong(0), c.getString(1), Computer(c.getString(2), c.getInt(3), c.getString(4)), Saved.Color.entries.find { it.name == c.getString(5) } ?: Saved.Color.GREY,
        c.getString(6), c.getInt(7) != 0, c.getInt(8) != 0, c.getLong(9))
    private companion object { const val VERSION = 1 }
}
