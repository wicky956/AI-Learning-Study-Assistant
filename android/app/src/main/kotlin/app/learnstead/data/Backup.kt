package app.learnstead.data

import android.database.Cursor
import androidx.room.withTransaction
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** All study data as one text. Two copies with the same [print] hold the same progress. */
class Copy(val data: String, val print: String)

/**
 * Copies every table, so that new columns are saved without a change here. A column that an older
 * copy does not have gets its default value, as it does when the app is updated.
 */
class Backup(private val db: StudyDatabase) {
    private val sql get() = db.openHelper.writableDatabase

    /** Null when the student has not started yet. */
    suspend fun make(): Copy? = db.withTransaction {
        if (db.dao().profile() == null) return@withTransaction null
        val tables = JSONObject()
        val print = StringBuilder()
        tableNames().forEach { table ->
            val rows = rows(table)
            tables.put(table, JSONArray(rows))
            // Opening the app on a new day adds these, but nothing that the student did.
            val done = when (table) {
                "readiness" -> emptyList()
                "days" -> rows.filter { it.getInt("cardsReviewed") > 0 || it.getInt("quizzesFinished") > 0 || it.getInt("finished") > 0 }
                else -> rows
            }
            print.append(table).append(JSONArray(done))
        }
        val text = JSONObject().put("version", sql.version).put("tables", tables).toString()
        Copy(pack(text), Digests.sha256(print.toString().toByteArray()).joinToString("") { "%02x".format(it) })
    }

    /** Replaces everything on this phone. The age never leaves a phone, so it comes from the student. */
    suspend fun restore(data: String, age: Int) {
        val json = try {
            withContext(Dispatchers.Default) { JSONObject(unpack(data)) }
        } catch (e: Exception) {
            throw StudyException("The saved progress couldn't be read.", e)
        }
        db.withTransaction {
            if (json.getInt("version") > sql.version) {
                throw StudyException("Your progress was saved with a newer Learnstead. Update the app on this phone, then try again.")
            }
            val saved = json.getJSONObject("tables")
            // A set may come before its subject.
            sql.execSQL("PRAGMA defer_foreign_keys = TRUE")
            val tables = tableNames()
            tables.forEach { sql.execSQL("DELETE FROM `$it`") }
            tables.forEach { table ->
                val rows = saved.optJSONArray(table) ?: return@forEach
                val known = sql.query("SELECT * FROM `$table` LIMIT 0").use { it.columnNames.toSet() }
                repeat(rows.length()) { i ->
                    val row = rows.getJSONObject(i)
                    val columns = row.keys().asSequence().filter { it in known }.toList()
                    sql.execSQL(
                        "INSERT INTO `$table` (${columns.joinToString { "`$it`" }}) VALUES (${columns.joinToString { "?" }})",
                        Array(columns.size) { row.get(columns[it]).takeUnless { value -> value == JSONObject.NULL } },
                    )
                }
            }
            sql.execSQL("UPDATE profile SET age = ?", arrayOf<Any?>(age))
        }
    }

    private fun tableNames(): List<String> =
        sql.query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }.filterNot { it.startsWith("sqlite_") || it.startsWith("android_") || it.startsWith("room_") }

    private fun rows(table: String): List<JSONObject> = sql.query("SELECT * FROM `$table`").use { c ->
        buildList {
            while (c.moveToNext()) {
                val row = JSONObject()
                repeat(c.columnCount) { i ->
                    row.put(
                        c.getColumnName(i),
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                            Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                            Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                            else -> c.getString(i)
                        },
                    )
                }
                if (table == "profile") row.put("age", 0)
                add(row)
            }
        }
    }

    private fun pack(text: String): String {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(text.toByteArray()) }
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    private fun unpack(data: String): String =
        GZIPInputStream(ByteArrayInputStream(Base64.getDecoder().decode(data))).use { it.readBytes().decodeToString() }
}
