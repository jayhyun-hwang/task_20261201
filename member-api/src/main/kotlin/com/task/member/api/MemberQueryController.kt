package com.task.member.api

import com.task.member.application.port.SortDirection
import com.task.member.application.query.GetMemberDetailHandler
import com.task.member.application.query.GetMemberDetailQuery
import com.task.member.application.query.GetMembersHandler
import com.task.member.application.query.GetMembersQuery
import com.task.member.application.query.InvalidQueryException
import com.task.member.domain.MemberId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Member Query", description = "멤버 조회 API")
@RestController
// 응답은 명세대로 JSON 만 낸다. (클래스패스의 YAML 변환기 때문에 Accept: application/yaml 이면 YAML 로 응답하던 것을 막는다)
@RequestMapping("/api", produces = [MediaType.APPLICATION_JSON_VALUE])
class MemberQueryController(
    private val getMembers: GetMembersHandler,
    private val getMemberDetail: GetMemberDetailHandler,
) {

    @Operation(
        summary = "멤버 목록 조회",
        description = "멤버 요약(ID, 이름, 소속 그룹 이름, 그룹 내 권한)을 이름 순으로 페이징해 반환한다. " +
            "그룹 정보는 group-api 를 페이지당 한 번 호출해 얻는다.",
    )
    @ApiResponse(responseCode = "200", description = "조회 성공 (범위를 넘은 페이지는 빈 목록)")
    @ApiResponse(
        responseCode = "400",
        description = "page·size·sort 오류 (INVALID_REQUEST)",
        content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ProblemDetail::class))],
    )
    @ApiResponse(
        responseCode = "503",
        description = "group-api 장애·타임아웃 (GROUP_SERVICE_UNAVAILABLE)",
        content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ProblemDetail::class))],
    )
    @GetMapping("/members")
    fun getMembers(
        @Parameter(description = "페이지 번호 (0부터 시작)", example = "0")
        @RequestParam(defaultValue = "0") page: Int,
        @Parameter(description = "페이지 크기 (1~${GetMembersQuery.MAX_SIZE})", example = "20")
        @RequestParam(defaultValue = "${GetMembersQuery.DEFAULT_SIZE}") size: Int,
        @Parameter(
            description = "정렬. 이름(name) 기준만 가능하다: `name,asc` 또는 `name,desc`. 이름이 같으면 ID 순으로 정렬한다.",
            example = "name,asc",
        )
        @RequestParam(defaultValue = "name,asc") sort: String,
    ): MemberListResponse =
        MemberListResponse.from(getMembers.handle(GetMembersQuery(page, size, parseSort(sort))))

    @Operation(summary = "멤버 상세 조회", description = "멤버 기본 정보와 소속 그룹 상세를 반환한다. 미소속이면 group 은 null 이다.")
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
        responseCode = "400",
        description = "멤버 ID 형식 오류 (INVALID_MEMBER_ID)",
        content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ProblemDetail::class))],
    )
    @ApiResponse(
        responseCode = "404",
        description = "멤버 없음 (MEMBER_NOT_FOUND)",
        content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ProblemDetail::class))],
    )
    @ApiResponse(
        responseCode = "503",
        description = "group-api 장애·타임아웃 (GROUP_SERVICE_UNAVAILABLE)",
        content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ProblemDetail::class))],
    )
    @GetMapping("/member/{memberId}")
    fun getMember(
        @Parameter(description = "멤버 ID", example = "tu3fgxd45k")
        @PathVariable memberId: String,
    ): MemberDetailResponse =
        MemberDetailResponse.from(getMemberDetail.handle(GetMemberDetailQuery(MemberId.of(memberId))))

    /** `name`, `name,asc`, `name,desc` 만 허용한다. (대소문자 무시) */
    private fun parseSort(raw: String): SortDirection {
        val parts = raw.split(",").map { it.trim().lowercase() }
        if (parts.first() != "name" || parts.size > 2) {
            throw InvalidQueryException("sort must be 'name,asc' or 'name,desc', but was '$raw'.")
        }
        return when (parts.getOrElse(1) { "asc" }) {
            "asc" -> SortDirection.ASC
            "desc" -> SortDirection.DESC
            else -> throw InvalidQueryException("sort direction must be 'asc' or 'desc', but was '$raw'.")
        }
    }
}
