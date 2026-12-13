package com.reader.app.core.util

import androidx.room.TypeConverter
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json

class Converters {

    @TypeConverter
    fun fromInstant(value: Long?): Instant? {
        return value?.let { Instant.fromEpochMilliseconds(it) }
    }

    @TypeConverter
    fun toInstant(value: Instant?): Long? {
        return value?.toEpochMilliseconds()
    }

    @TypeConverter
    fun fromLocalDateTime(value: Long?): LocalDateTime? {
        return value?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC) }
    }

    @TypeConverter
    fun toLocalDateTime(value: LocalDateTime?): Long? {
        return value?.toInstant(TimeZone.UTC)?.toEpochMilliseconds()
    }

    @TypeConverter
    fun fromByteArray(value: ByteArray?): String? {
        return value?.let { String(it) }
    }

    @TypeConverter
    fun toByteArray(value: String?): ByteArray? {
        return value?.toByteArray()
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
    }
}
