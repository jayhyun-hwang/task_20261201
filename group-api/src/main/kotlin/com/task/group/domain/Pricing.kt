package com.task.group.domain

/** 그룹 요금제. [displayName] 은 API 응답에 쓰는 표기다. */
enum class Pricing(val displayName: String) {
    FREE("Free"),
    ADVANCED("Advanced"),
    PREMIUM("Premium"),
}
