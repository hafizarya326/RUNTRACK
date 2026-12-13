package com.runtrack.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.runtrack.app.data.model.RunEntity
import com.runtrack.app.data.model.TrackPointEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Room Database lokal RUNTRACK — skema v1 final (ATURAN.md Bagian 5.2 & 7).
 * WAJIB exportSchema = true dan DILARANG memakai destructive migration.
 */
@Database(
    entities = [RunEntity::class, TrackPointEntity::class],
    version = RunDatabase.SCHEMA_VERSION,
    exportSchema = true
)
@TypeConverters(RunConverters::class)
abstract class RunDatabase : RoomDatabase() {

    abstract fun runDao(): RunDao

    /**
     * Memaksa WAL checkpoint (TRUNCATE) sebelum menyalin snapshot file database untuk backup ZIP
     * (ATURAN.md Bagian 14.7).
     */
    fun checkpointWal() {
        val db = openHelper.writableDatabase
        db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
            if (cursor.moveToFirst()) {
                // Membaca baris hasil memastikan SQLite menyelesaikan checkpoint penuh
                cursor.getInt(0)
            }
        }
    }

    companion object {
        const val SCHEMA_VERSION = 1
        const val DATABASE_NAME = "runtrack.db"

        fun create(context: Context): RunDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                RunDatabase::class.java,
                DATABASE_NAME
            ).build()
    }
}

/**
 * Pemegang instance RunDatabase yang mendukung penutupan dan pemuatan ulang bersih
 * saat Restore ZIP sehingga seluruh Flow UI otomatis menyegarkan data baru (ATURAN.md 14.7.5).
 */
class RunDatabaseProvider(
    private val context: Context
) {
    private val mutableDatabase = MutableStateFlow(RunDatabase.create(context))
    val databaseFlow: StateFlow<RunDatabase> = mutableDatabase.asStateFlow()

    val current: RunDatabase
        get() = mutableDatabase.value

    fun closeCurrent() {
        val db = mutableDatabase.value
        if (db.isOpen) {
            db.close()
        }
    }

    fun reopen(): RunDatabase {
        val previous = mutableDatabase.value
        if (previous.isOpen) {
            previous.close()
        }
        val fresh = RunDatabase.create(context)
        mutableDatabase.value = fresh
        return fresh
    }
}
