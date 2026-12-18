package com.runtrack.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.runtrack.app.data.model.RunEntity
import com.runtrack.app.data.model.TrackPointEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal fun checkpointComplete(busy: Int, frames: Int, copied: Int): Boolean =
    busy == 0 && frames == copied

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
            check(cursor.moveToFirst() && checkpointComplete(
                cursor.getInt(0), cursor.getInt(1), cursor.getInt(2)
            )) {
                "Database masih sibuk. Coba lagi setelah penyimpanan selesai."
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
    internal val writeMutex = Mutex()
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
