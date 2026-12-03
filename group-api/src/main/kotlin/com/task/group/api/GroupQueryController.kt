package com.task.group.api

import com.task.group.application.query.GetGroupSummariesHandler
import com.task.group.application.query.GetGroupSummariesQuery
import com.task.group.application.query.GetMemberGroupHandler
import com.task.group.application.query.GetMemberGroupQuery
import com.task.group.domain.MemberId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Group Query (internal)", description = "member-api 가 호출하는 그룹 조회 API")
@RestController
// 응답은 명세대로 JSON 만 낸다. (클래스패스의 YAML 변환기 때문에 Accept: application/yaml 이면 YAML 로 응답하던 것을 막는다)
@RequestMapping("/api", produces = [MediaType.APPLICATION_JSON_VALUE])
class GroupQueryController(
    private val getGroupSummaries: GetGroupSummariesHandler,
    private val getMemberGroup: GetMemberGroupHandler,
) {

    @Operation(
        summary = "멤버 ID 배열 기반 그룹 요약",
        description = "멤버들이 소속된 그룹의 이름과 그룹 내 권한을 반환한다. " +
            "소속 그룹이 없거나 존재하지 않는 멤버 ID 는 결과에서 빠지고, 중복 ID 는 하나로 합친다.",
    )
    @ApiResponse(responseCode = "200", description = "조회 성공 (소속 그룹이 하나도 없으면 groups 는 빈 배열)")
    @ApiResponse(
        responseCode = "400",
        description = "memberIds 누락·빈 값·100개 초과(INVALID_REQUEST), 형식 오류(INVALID_MEMBER_ID)",
        content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ProblemDetail::class))],
    )
    @GetMapping("/groups/summary")
    fun getGroupSummaries(
        @Parameter(
            description = "멤버 ID 목록 (1~${GetGroupSummariesQuery.MAX_MEMBER_IDS}개). 쉼표로 구분하거나 파라미터를 반복한다.",
            example = "tu3fgxd45k,dj8fy4bewk",
        )
        @RequestParam memberIds: List<String>,
    ): GroupSummaryListResponse {
        val ids = memberIds
            .flatMap { it.split(",") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map(MemberId::of)
            .toSet()
        return GroupSummaryListResponse.from(getGroupSummaries.handle(GetGroupSummariesQuery(ids)))
    }

    @Operation(summary = "특정 멤버의 소속 그룹 상세", description = "멤버 ID 를 받아 해당 멤버가 소속된 그룹의 상세 정보를 반환한다.")
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
        responseCode = "400",
        description = "memberId 누락(INVALID_REQUEST), 형식 오류(INVALID_MEMBER_ID)",
        content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ProblemDetail::class))],
    )
    @ApiResponse(
        responseCode = "404",
        description = "소속 그룹 없음(MEMBER_GROUP_NOT_FOUND)",
        content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ProblemDetail::class))],
    )
    @GetMapping("/group")
    fun getMemberGroup(
        @Parameter(description = "멤버 ID", example = "tu3fgxd45k")
        @RequestParam memberId: String,
    ): MemberGroupResponse =
        MemberGroupResponse.from(getMemberGroup.handle(GetMemberGroupQuery(MemberId.of(memberId.trim()))))
}
