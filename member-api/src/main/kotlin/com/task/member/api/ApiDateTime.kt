package com.task.member.api

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** API 응답의 시각 표기. 명세 형식(`yyyy-MM-dd HH:mm`)을 따르고 항상 UTC 다. 시간대 변환은 클라이언트가 한다. */
object ApiDateTime {
    const val PATTERN = "yyyy-MM-dd HH:mm"

    private val FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern(PATTERN).withZone(ZoneOffset.UTC)

    fun format(instant: Instant): String = FORMATTER.format(instant)
}
