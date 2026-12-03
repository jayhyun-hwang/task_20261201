package com.task.member.infrastructure.groupclient

import com.task.member.application.port.GroupMembership
import com.task.member.application.port.GroupQueryPort
import com.task.member.application.port.GroupServiceContractException
import com.task.member.application.port.GroupServiceUnavailableException
import com.task.member.application.port.MemberGroup
import com.task.member.domain.InvalidMemberIdException
import com.task.member.domain.MemberId
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.resilience.annotation.Retryable
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClientException
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * group-api 를 호출해 [GroupQueryPort] 를 구현한다.
 * - 연결 실패·타임아웃·5xx → [GroupServiceUnavailableException] (1회 재시도 후에도 실패하면 그대로 올라간다)
 * - 예상하지 못한 4xx·해석할 수 없는 응답·형식이 틀린 값 → [GroupServiceContractException] (재시도하지 않는다)
 * - /api/group 의 404 MEMBER_GROUP_NOT_FOUND → 미소속(null)
 */
@Component
class GroupQueryAdapter(
    private val client: GroupApiClient,
) : GroupQueryPort {

    private val log = LoggerFactory.getLogger(javaClass)

    @Retryable(includes = [GroupServiceUnavailableException::class], maxRetries = 1, delay = 100)
    override fun findMemberships(memberIds: Collection<MemberId>): Map<MemberId, GroupMembership> {
        val payload = call("GET /api/groups/summary") { client.getGroupSummaries(memberIds.map { it.value }) }
        return payload.groups
            .flatMap { group -> group.members.map { parseMemberId(it.memberId) to GroupMembership(group.groupName, it.permission) } }
            .toMap()
    }

    @Retryable(includes = [GroupServiceUnavailableException::class], maxRetries = 1, delay = 100)
    override fun findGroupOf(memberId: MemberId): MemberGroup? {
        val payload = try {
            call("GET /api/group") { client.getMemberGroup(memberId.value) }
        } catch (e: MemberGroupNotFound) {
            return null
        }
        return MemberGroup(
            groupId = payload.groupId,
            groupName = payload.groupName,
            registeredAt = parseUtc(payload.registeredDate),
            pricing = payload.pricing,
            permission = payload.permission,
        )
    }

    private fun <T> call(operation: String, block: () -> T): T = try {
        block()
    } catch (e: HttpClientErrorException) {
        if (e.statusCode == HttpStatus.NOT_FOUND && problemCode(e) == MEMBER_GROUP_NOT_FOUND) throw MemberGroupNotFound()
        log.error("group-api contract violation: {} -> {} {}", operation, e.statusCode, e.responseBodyAsString)
        throw GroupServiceContractException("group-api returned unexpected ${e.statusCode} for $operation", e)
    } catch (e: HttpServerErrorException) {
        log.warn("group-api error: {} -> {}", operation, e.statusCode)
        throw GroupServiceUnavailableException("group-api returned ${e.statusCode} for $operation", e)
    } catch (e: ResourceAccessException) {
        log.warn("group-api unreachable: {} -> {}", operation, e.message)
        throw GroupServiceUnavailableException("group-api is unreachable for $operation", e)
    } catch (e: RestClientException) {
        log.error("group-api response could not be read: {}", operation, e)
        throw GroupServiceContractException("group-api returned an unreadable response for $operation", e)
    }

    private fun problemCode(e: HttpClientErrorException): String? =
        runCatching { e.getResponseBodyAs(GroupApiProblemPayload::class.java)?.code }.getOrNull()

    /** group-api 가 돌려준 ID 의 형식 오류는 사용자 요청 오류(400)가 아니라 group-api 의 계약 위반이다. */
    private fun parseMemberId(value: String) = try {
        MemberId.of(value)
    } catch (e: InvalidMemberIdException) {
        throw GroupServiceContractException("group-api returned an invalid memberId: '$value'", e)
    }

    private fun parseUtc(value: String) = try {
        LocalDateTime.parse(value, GROUP_API_DATE_TIME).toInstant(ZoneOffset.UTC)
    } catch (e: Exception) {
        throw GroupServiceContractException("group-api returned an invalid registeredDate: '$value'", e)
    }

    /** 내부 흐름 제어용. 미소속을 뜻한다. */
    private class MemberGroupNotFound : RuntimeException(null, null, false, false)

    private companion object {
        const val MEMBER_GROUP_NOT_FOUND = "MEMBER_GROUP_NOT_FOUND"
        val GROUP_API_DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    }
}
