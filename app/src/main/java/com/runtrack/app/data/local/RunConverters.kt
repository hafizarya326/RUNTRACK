package com.runtrack.app.data.local

import androidx.room.TypeConverter
import com.runtrack.app.domain.model.RunStatus

class RunConverters {

    @TypeConverter
    fun fromRunStatus(status: RunStatus): String = status.name

    @TypeConverter
    fun toRunStatus(value: String): RunStatus =
        RunStatus.entries.firstOrNull { it.name == value } ?: RunStatus.FINISHED
}
