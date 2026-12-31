package hyro.music.bish4l.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import timber.log.Timber

/**
 * Opens the library, also one that was restored from a backup of a related music app (Metrolist, OuterTune and
 * others). Those share Hyro's file name and version numbers but have other columns, so the normal update fails.
 */
class LibraryRescueFactory : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
                .name(configuration.name)
                .callback(LibraryRescue(configuration.context, configuration.callback))
                .noBackupDirectory(configuration.useNoBackupDirectory)
                .allowDataLossOnRecovery(configuration.allowDataLossOnRecovery)
                .build(),
        )
}

/**
 * Runs the normal update of [room] first. Only when the library's layout makes that fail, it is undone, and the
 * songs, playlists and likes are copied into Hyro's own empty tables instead.
 */
private class LibraryRescue(
    private val context: Context,
    private val room: SupportSQLiteOpenHelper.Callback,
) : SupportSQLiteOpenHelper.Callback(room.version) {
    override fun onConfigure(db: SupportSQLiteDatabase) = room.onConfigure(db)
    override fun onCreate(db: SupportSQLiteDatabase) = room.onCreate(db)
    override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = room.onDowngrade(db, oldVersion, newVersion)
    override fun onCorruption(db: SupportSQLiteDatabase) = room.onCorruption(db)

    // Android runs this in a transaction: if it throws, the file stays as it was.
    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("SAVEPOINT before_update")
        try {
            room.onUpgrade(db, oldVersion, newVersion)
        } catch (e: Exception) {
            if (!e.isAboutLayout()) throw e
            Timber.tag("LibraryRescue").w(e, "Update from $oldVersion failed, rebuilding the library")
            // Up to Android 8.1 a statement that starts with ROLLBACK ends the whole transaction; the ; prevents that.
            db.execSQL(";ROLLBACK TO before_update")
            try {
                rebuild(db)
            } catch (second: Exception) {
                e.addSuppressed(second)
                throw e
            }
        }
        db.execSQL("RELEASE before_update")
    }

    // A backup of another app can also carry Hyro's current version number; then no update runs, and Room refuses it here.
    override fun onOpen(db: SupportSQLiteDatabase) {
        try {
            room.onOpen(db)
        } catch (e: IllegalStateException) {
            Timber.tag("LibraryRescue").w(e, "Library has another layout, rebuilding it")
            db.beginTransaction()
            try {
                rebuild(db)
                db.setTransactionSuccessful()
            } catch (second: Exception) {
                e.addSuppressed(second)
                throw e
            } finally {
                db.endTransaction()
            }
            room.onOpen(db)
        }
    }

    /** Not for a full disk or a damaged file, which have exceptions of their own. */
    private fun Exception.isAboutLayout() =
        this is IllegalStateException || this is SQLiteConstraintException || javaClass == SQLiteException::class.java

    private fun rebuild(db: SupportSQLiteDatabase) {
        db.names("trigger").forEach { db.execSQL("DROP TRIGGER `$it`") }
        db.names("view").forEach { db.execSQL("DROP VIEW `$it`") }
        val tables = hyroTables().intersect(db.names("table").toSet())
        tables.forEach { table ->
            // A renamed table keeps its indexes, and Hyro's new ones need the names.
            db.names("index", "AND tbl_name = '$table' AND sql IS NOT NULL").forEach { db.execSQL("DROP INDEX `$it`") }
            db.execSQL("ALTER TABLE `$table` RENAME TO `$OLD$table`")
        }
        room.onCreate(db)
        tables.forEach { table ->
            copy(db, table)
            db.execSQL("DROP TABLE `$OLD$table`")
        }
    }

    private fun copy(db: SupportSQLiteDatabase, table: String) {
        val old = db.columns(OLD + table).map { it.name }.toSet()
        val copied = db.columns(table).mapNotNull { column ->
            val name = "`${column.name}`"
            when {
                column.name in old -> name to if (column.required && !column.isKey) "ifnull($name, ${column.normal})" else name
                !column.isKey -> name to column.normal
                column.isText -> error("$table has no ${column.name}")
                else -> null // SQLite numbers the rows itself
            }
        }
        db.execSQL(
            "INSERT OR IGNORE INTO `$table` (${copied.joinToString { it.first }}) " +
                "SELECT ${copied.joinToString { it.second }} FROM `$OLD$table`",
        )
    }

    /** The tables Hyro uses, read from an empty library in memory. */
    private fun hyroTables(): Set<String> = FrameworkSQLiteOpenHelperFactory().create(
        SupportSQLiteOpenHelper.Configuration.builder(context).name(null).callback(
            object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) = room.onCreate(db)
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            },
        ).build(),
    ).use { it.writableDatabase.names("table").toSet() }

    private fun SupportSQLiteDatabase.names(type: String, where: String = ""): List<String> =
        query(
            "SELECT name FROM sqlite_master WHERE type = '$type' AND name NOT LIKE 'sqlite%' " +
                "AND name NOT IN ('android_metadata', 'room_master_table') $where",
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    private class Column(val name: String, val isText: Boolean, val required: Boolean, val isKey: Boolean, val normal: String)

    private fun SupportSQLiteDatabase.columns(table: String): List<Column> =
        query("PRAGMA table_info(`$table`)").use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val isText = cursor.getString(cursor.getColumnIndexOrThrow("type")) == "TEXT"
                    val required = cursor.getInt(cursor.getColumnIndexOrThrow("notnull")) == 1
                    val normal = when (val default = cursor.getString(cursor.getColumnIndexOrThrow("dflt_value"))) {
                        null -> if (!required) "NULL" else if (isText) "''" else "0"
                        // SQLite before 3.23 (Android 10 and older) does not know these words.
                        "true" -> "1"
                        "false" -> "0"
                        else -> default
                    }
                    add(
                        Column(
                            name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                            isText = isText,
                            required = required,
                            isKey = cursor.getInt(cursor.getColumnIndexOrThrow("pk")) > 0,
                            normal = normal,
                        ),
                    )
                }
            }
        }

    private companion object {
        const val OLD = "before_update_"
    }
}
