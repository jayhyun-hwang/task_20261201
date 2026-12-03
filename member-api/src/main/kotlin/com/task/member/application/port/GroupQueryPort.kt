package com.task.member.application.port

import com.task.member.domain.MemberId
import java.time.Instant

/**
 * 멤버의 그룹 정보를 얻는 포트. 구현은 group-api 를 HTTP 로 호출한다.
 * 호출 방식(HTTP·캐시 등)이 바뀌어도 application 계층은 이 인터페이스만 안다.
 */
interface GroupQueryPort {

    /** 멤버 ID 들의 소속 그룹 이름·권한. 미소속 멤버는 결과 Map 에 없다. */
    fun findMemberships(memberIds: Collection<MemberId>): Map<MemberId, GroupMembership>

    /** 멤버의 소속 그룹 상세. 미소속이면 null 이다. */
    fun findGroupOf(memberId: MemberId): MemberGroup?
}

data class GroupMembership(
    val groupName: String,
    val permission: String,
)

data class MemberGroup(
    val groupId: String,
    val groupName: String,
    val registeredAt: Instant,
    val pricing: String,
    val permission: String,
)

/** group-api 에 연결할 수 없거나, 타임아웃이거나, 5xx 를 반환했다. (재시도 대상) */
class GroupServiceUnavailableException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/** group-api 가 약속과 다른 응답(예상하지 못한 4xx, 해석할 수 없는 본문)을 반환했다. */
class GroupServiceContractException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
