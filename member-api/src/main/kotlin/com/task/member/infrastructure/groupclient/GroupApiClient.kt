package com.task.member.infrastructure.groupclient

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.service.annotation.GetExchange
import org.springframework.web.service.annotation.HttpExchange

/**
 * group-api HTTP 클라이언트(HTTP Interface). 구현체는 Spring 이 만든다.
 * 서비스 간 코드 공유 금지 원칙에 따라 요청·응답 타입은 group-api 의 OpenAPI 문서를 보고 member-api 가 직접 정의한다.
 */
@HttpExchange("/api")
interface GroupApiClient {

    @GetExchange("/groups/summary")
    fun getGroupSummaries(@RequestParam memberIds: List<String>): GroupSummaryListPayload

    @GetExchange("/group")
    fun getMemberGroup(@RequestParam memberId: String): MemberGroupPayload
}

// 모르는 필드는 무시한다(Tolerant Reader). group-api 가 필드를 추가해도 member-api 는 깨지지 않는다.

@JsonIgnoreProperties(ignoreUnknown = true)
data class GroupSummaryListPayload(
    val groups: List<GroupSummaryPayload>,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class GroupSummaryPayload(
    val groupId: String,
    val groupName: String,
    val members: List<GroupMemberPayload>,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class GroupMemberPayload(
    val memberId: String,
    val permission: String,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class MemberGroupPayload(
    val memberId: String,
    val groupId: String,
    val groupName: String,
    /** UTC, `yyyy-MM-dd HH:mm` */
    val registeredDate: String,
    val pricing: String,
    val permission: String,
)

/** group-api 오류 응답(ProblemDetail) 중 member-api 가 쓰는 필드. */
@JsonIgnoreProperties(ignoreUnknown = true)
data class GroupApiProblemPayload(
    val status: Int? = null,
    val code: String? = null,
)
