package com.task.group.application.query

import com.task.group.domain.MemberId
import com.task.group.domain.Permission
import com.task.group.domain.Pricing
import java.time.Instant

/** 그룹 요약 조회 모델. [members] 에는 요청한 멤버 중 이 그룹 소속인 멤버만 담는다. */
data class GroupSummaryView(
    val groupId: String,
    val groupName: String,
    val totalMemberCount: Int,
    val members: List<GroupMemberView>,
)

data class GroupMemberView(
    val memberId: MemberId,
    val permission: Permission,
)

/** 특정 멤버의 소속 그룹 상세 조회 모델. [registeredAt] 은 멤버가 그룹에 추가된 시각(UTC)이다. */
data class MemberGroupView(
    val memberId: MemberId,
    val groupId: String,
    val groupName: String,
    val registeredAt: Instant,
    val pricing: Pricing,
    val permission: Permission,
)
