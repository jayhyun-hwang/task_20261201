package com.task.group.api

import com.task.group.application.query.GroupSummaryView
import com.task.group.application.query.MemberGroupView
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "멤버 ID 배열 기반 그룹 요약")
data class GroupSummaryListResponse(
    @field:Schema(description = "요청한 멤버들이 소속된 그룹. 그룹 이름 순")
    val groups: List<GroupSummaryResponse>,
) {
    companion object {
        fun from(views: List<GroupSummaryView>) = GroupSummaryListResponse(
            groups = views.map { view ->
                GroupSummaryResponse(
                    groupId = view.groupId,
                    groupName = view.groupName,
                    totalMemberCount = view.totalMemberCount,
                    members = view.members.map { GroupMemberResponse(it.memberId.value, it.permission.displayName) },
                )
            },
        )
    }
}

data class GroupSummaryResponse(
    @field:Schema(example = "arutjf9348")
    val groupId: String,
    @field:Schema(example = "Test1")
    val groupName: String,
    @field:Schema(description = "그룹 전체 인원 (요청한 멤버 수가 아니다)", example = "2")
    val totalMemberCount: Int,
    @field:Schema(description = "요청한 멤버 중 이 그룹 소속인 멤버")
    val members: List<GroupMemberResponse>,
)

data class GroupMemberResponse(
    @field:Schema(example = "tu3fgxd45k")
    val memberId: String,
    @field:Schema(description = "그룹 내 권한", allowableValues = ["Viewer", "Editor", "Admin"], example = "Editor")
    val permission: String,
)

@Schema(description = "특정 멤버의 소속 그룹 상세")
data class MemberGroupResponse(
    @field:Schema(example = "tu3fgxd45k")
    val memberId: String,
    @field:Schema(example = "arutjf9348")
    val groupId: String,
    @field:Schema(example = "Test1")
    val groupName: String,
    @field:Schema(description = "멤버가 그룹에 추가된 시각 (UTC, ${ApiDateTime.PATTERN})", example = "2026-08-15 13:00")
    val registeredDate: String,
    @field:Schema(allowableValues = ["Free", "Advanced", "Premium"], example = "Premium")
    val pricing: String,
    @field:Schema(description = "그룹 내 권한", allowableValues = ["Viewer", "Editor", "Admin"], example = "Editor")
    val permission: String,
) {
    companion object {
        fun from(view: MemberGroupView) = MemberGroupResponse(
            memberId = view.memberId.value,
            groupId = view.groupId,
            groupName = view.groupName,
            registeredDate = ApiDateTime.format(view.registeredAt),
            pricing = view.pricing.displayName,
            permission = view.permission.displayName,
        )
    }
}
