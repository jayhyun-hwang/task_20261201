package com.task.member.api

import com.task.member.application.query.MemberDetailView
import com.task.member.application.query.MemberPageView
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "멤버 목록 한 페이지")
data class MemberListResponse(
    val members: List<MemberSummaryResponse>,
    val page: PageResponse,
) {
    companion object {
        fun from(view: MemberPageView) = MemberListResponse(
            members = view.members.map {
                MemberSummaryResponse(id = it.id.value, name = it.name, group = it.groupName, permission = it.permission)
            },
            page = PageResponse(
                number = view.page,
                size = view.size,
                totalElements = view.totalElements,
                totalPages = view.totalPages,
            ),
        )
    }
}

data class MemberSummaryResponse(
    @field:Schema(example = "tu3fgxd45k")
    val id: String,
    @field:Schema(example = "user1")
    val name: String,
    @field:Schema(description = "소속 그룹 이름. 미소속이면 null", example = "Test1", nullable = true)
    val group: String?,
    @field:Schema(
        description = "그룹 내 권한. 미소속이면 null",
        allowableValues = ["Viewer", "Editor", "Admin"],
        example = "Editor",
        nullable = true,
    )
    val permission: String?,
)

@Schema(description = "페이징 정보")
data class PageResponse(
    @field:Schema(description = "현재 페이지 (0부터 시작)", example = "0")
    val number: Int,
    @field:Schema(description = "페이지 크기", example = "20")
    val size: Int,
    @field:Schema(description = "전체 멤버 수", example = "100")
    val totalElements: Long,
    @field:Schema(description = "전체 페이지 수", example = "5")
    val totalPages: Int,
)

@Schema(description = "멤버 상세")
data class MemberDetailResponse(
    @field:Schema(example = "tu3fgxd45k")
    val id: String,
    @field:Schema(example = "user1")
    val name: String,
    @field:Schema(example = "user1@company.com")
    val email: String,
    @field:Schema(example = "seoul, gangnamgu", nullable = true)
    val address: String?,
    @field:Schema(description = "멤버가 가입한 시각 (UTC, ${ApiDateTime.PATTERN})", example = "2026-08-15 13:00")
    val registeredDate: String,
    @field:Schema(description = "소속 그룹 상세. 미소속이면 null", nullable = true)
    val group: MemberGroupResponse?,
) {
    companion object {
        fun from(view: MemberDetailView) = MemberDetailResponse(
            id = view.id.value,
            name = view.name,
            email = view.email,
            address = view.address,
            registeredDate = ApiDateTime.format(view.registeredAt),
            group = view.group?.let {
                MemberGroupResponse(
                    id = it.id,
                    name = it.name,
                    registeredDate = ApiDateTime.format(it.registeredAt),
                    pricing = it.pricing,
                    permission = it.permission,
                )
            },
        )
    }
}

data class MemberGroupResponse(
    @field:Schema(example = "arutjf9348")
    val id: String,
    @field:Schema(example = "Test1")
    val name: String,
    @field:Schema(description = "멤버가 그룹에 추가된 시각 (UTC, ${ApiDateTime.PATTERN})", example = "2026-08-15 13:00")
    val registeredDate: String,
    @field:Schema(allowableValues = ["Free", "Advanced", "Premium"], example = "Premium")
    val pricing: String,
    @field:Schema(description = "그룹 내 권한", allowableValues = ["Viewer", "Editor", "Admin"], example = "Editor")
    val permission: String,
)
