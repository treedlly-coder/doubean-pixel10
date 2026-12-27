package com.github.bumblebee202111.doubean.core.network.util

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

object DoubanLocalDateTimeSerializer : KSerializer<LocalDateTime> {
    private val defaultFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val noSecondsFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("DoubanLocalDateTime", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDateTime) {
        encoder.encodeString(value.format(defaultFormatter))
    }

    override fun deserialize(decoder: Decoder): LocalDateTime {
        val raw = decoder.decodeString().trim()
        return parseOrNull(raw) ?: LocalDateTime.now()
    }

    internal fun parseOrNull(raw: String): LocalDateTime? {
        if (raw.isEmpty()) return null
        return runCatching { LocalDateTime.parse(raw, defaultFormatter) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(raw, noSecondsFormatter) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE_TIME) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(raw).toLocalDateTime() }.getOrNull()
            ?: runCatching { LocalDate.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE).atStartOfDay() }.getOrNull()
    }
}

object NullableDoubanLocalDateTimeSerializer : KSerializer<LocalDateTime?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("NullableDoubanLocalDateTime", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDateTime?) {
        if (value == null) {
            encoder.encodeString("")
        } else {
            DoubanLocalDateTimeSerializer.serialize(encoder, value)
        }
    }

    override fun deserialize(decoder: Decoder): LocalDateTime? {
        val raw = runCatching { decoder.decodeString().trim() }.getOrNull() ?: return null
        return DoubanLocalDateTimeSerializer.parseOrNull(raw)
    }
}
