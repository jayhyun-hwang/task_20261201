package com.task.member.application.port

import com.task.member.domain.MemberId
import java.time.Instant

/** member-db 에서 멤버 조회 모델을 읽는 포트. */
interface MemberReadPort {

    /** 이름 순(동명이인은 ID 순)으로 정렬한 한 구간을 반환한다. */
    fun findPage(offset: Long, limit: Int, direction: SortDirection): List<MemberListItem>

    fun count(): Long

    fun findById(id: MemberId): MemberProfile?
}

enum class SortDirection { ASC, DESC }

/** 목록 조회용 최소 정보. */
data class MemberListItem(
    val id: MemberId,
    val name: String,
)

/** 상세 조회용 기본 정보. */
data class MemberProfile(
    val id: MemberId,
    val name: String,
    val email: String,
    val address: String?,
    val registeredAt: Instant,
)
