package com.task.member.application.query

import com.task.member.domain.MemberId
import java.time.Instant

/** 멤버 목록 한 페이지. */
data class MemberPageView(
    val members: List<MemberSummaryView>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
) {
    val totalPages: Int = ((totalElements + size - 1) / size).toInt()
}

/** 멤버 요약. 그룹 미소속이면 [groupName]·[permission] 이 null 이다. */
data class MemberSummaryView(
    val id: MemberId,
    val name: String,
    val groupName: String?,
    val permission: String?,
)

/** 멤버 상세. 그룹 미소속이면 [group] 이 null 이다. */
data class MemberDetailView(
    val id: MemberId,
    val name: String,
    val email: String,
    val address: String?,
    val registeredAt: Instant,
    val group: MemberGroupView?,
)

/** 멤버가 소속된 그룹. [registeredAt] 은 멤버가 그룹에 추가된 시각(UTC)이다. */
data class MemberGroupView(
    val id: String,
    val name: String,
    val registeredAt: Instant,
    val pricing: String,
    val permission: String,
)
