package com.github.bumblebee202111.doubean.data.db

import androidx.room.TypeConverter
import com.github.bumblebee202111.doubean.util.DATETIME_PATTERN_DEFAULT
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class DateTimeConverters {
    private val dateTimeFormatter = DateTimeFormatter.ofPattern(DATETIME_PATTERN_DEFAULT)

    @TypeConverter
    fun stringToLocalDateTime(text: String?): LocalDateTime? {
        return text?.let { LocalDateTime.parse(it, dateTimeFormatter) }
    }

    @TypeConverter
    fun localDateTimeToString(localDateTime: LocalDateTime?): String? {
        return localDateTime?.format(dateTimeFormatter)
    }
}