package com.ddlradar.app.data.db

import androidx.room.TypeConverter
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.ParseSource
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.model.TaskType

class Converters {
    @TypeConverter
    fun fromPlatformType(value: PlatformType): String = value.name

    @TypeConverter
    fun toPlatformType(value: String): PlatformType =
        runCatching { PlatformType.valueOf(value) }.getOrDefault(PlatformType.NATIVE_APP)

    @TypeConverter
    fun fromMiniProgramHost(value: MiniProgramHost): String = value.name

    @TypeConverter
    fun toMiniProgramHost(value: String): MiniProgramHost =
        runCatching { MiniProgramHost.valueOf(value) }.getOrDefault(MiniProgramHost.NONE)

    @TypeConverter
    fun fromTaskType(value: TaskType): String = value.name

    @TypeConverter
    fun toTaskType(value: String): TaskType =
        runCatching { TaskType.valueOf(value) }.getOrDefault(TaskType.OTHER)

    @TypeConverter
    fun fromTaskStatus(value: TaskStatus): String = value.name

    @TypeConverter
    fun toTaskStatus(value: String): TaskStatus =
        runCatching { TaskStatus.valueOf(value) }.getOrDefault(TaskStatus.PENDING)

    @TypeConverter
    fun fromParseSource(value: ParseSource): String = value.name

    @TypeConverter
    fun toParseSource(value: String): ParseSource =
        runCatching { ParseSource.valueOf(value) }.getOrDefault(ParseSource.MANUAL)

    @TypeConverter
    fun fromLogDecision(value: LogDecision): String = value.name

    @TypeConverter
    fun toLogDecision(value: String): LogDecision =
        runCatching { LogDecision.valueOf(value) }.getOrDefault(LogDecision.REJECTED_NOISE)
}
