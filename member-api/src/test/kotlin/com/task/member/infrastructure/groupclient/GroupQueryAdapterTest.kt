package com.task.member.infrastructure.groupclient

import com.task.member.application.port.GroupMembership
import com.task.member.application.port.GroupServiceContractException
import com.task.member.application.port.GroupServiceUnavailableException
import com.task.member.application.port.MemberGroup
import com.task.member.domain.MemberId
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.client.ResourceAccessException
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant

/** group-api 응답을 포트 모델로 바꾸고, 실패를 원인별 예외로 옮기는지 검증한다. (재시도는 e2e 에서 검증) */
class GroupQueryAdapterTest {

    private val client = mockk<GroupApiClient>()
    private val adapter = GroupQueryAdapter(client)

    private val member1 = MemberId.of("tu3fgxd45k")
    private val member2 = MemberId.of("dj8fy4bewk")

    @Test
    fun `summary 응답을 멤버별 그룹 이름·권한 Map 으로 바꾼다`() {
        every { client.getGroupSummaries(listOf("tu3fgxd45k", "dj8fy4bewk")) } returns GroupSummaryListPayload(
            listOf(
                GroupSummaryPayload(
                    groupId = "arutjf9348",
                    groupName = "Test1",
                    members = listOf(GroupMemberPayload("tu3fgxd45k", "Editor"), GroupMemberPayload("dj8fy4bewk", "Viewer")),
                ),
            ),
        )

        assertThat(adapter.findMemberships(listOf(member1, member2))).isEqualTo(
            mapOf(member1 to GroupMembership("Test1", "Editor"), member2 to GroupMembership("Test1", "Viewer")),
        )
    }

    @Test
    fun `group 응답의 UTC 시각 문자열을 Instant 로 바꾼다`() {
        every { client.getMemberGroup("tu3fgxd45k") } returns
            MemberGroupPayload("tu3fgxd45k", "arutjf9348", "Test1", "2026-08-15 13:00", "Premium", "Editor")

        assertThat(adapter.findGroupOf(member1)).isEqualTo(
            MemberGroup("arutjf9348", "Test1", Instant.parse("2026-08-15T13:00:00Z"), "Premium", "Editor"),
        )
    }

    @Test
    fun `5xx 는 GroupServiceUnavailableException`() {
        every { client.getMemberGroup(any()) } throws
            HttpServerErrorException.create(HttpStatus.INTERNAL_SERVER_ERROR, "error", org.springframework.http.HttpHeaders(), ByteArray(0), null)

        assertThatThrownBy { adapter.findGroupOf(member1) }.isInstanceOf(GroupServiceUnavailableException::class.java)
    }

    @Test
    fun `연결 실패·타임아웃은 GroupServiceUnavailableException`() {
        every { client.getGroupSummaries(any()) } throws ResourceAccessException("timeout", SocketTimeoutException("Read timed out"))

        assertThatThrownBy { adapter.findMemberships(listOf(member1)) }
            .isInstanceOf(GroupServiceUnavailableException::class.java)
    }

    @Test
    fun `예상하지 못한 4xx 는 GroupServiceContractException`() {
        every { client.getGroupSummaries(any()) } throws
            HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad", org.springframework.http.HttpHeaders(), ByteArray(0), null)

        assertThatThrownBy { adapter.findMemberships(listOf(member1)) }
            .isInstanceOf(GroupServiceContractException::class.java)
    }

    @Test
    fun `code 가 없는 404 는 미소속이 아니라 계약 위반이다`() {
        every { client.getMemberGroup(any()) } throws
            HttpClientErrorException.create(HttpStatus.NOT_FOUND, "not found", org.springframework.http.HttpHeaders(), ByteArray(0), null)

        assertThatThrownBy { adapter.findGroupOf(member1) }.isInstanceOf(GroupServiceContractException::class.java)
    }

    @Test
    fun `시각 형식이 다르면 GroupServiceContractException`() {
        every { client.getMemberGroup(any()) } returns
            MemberGroupPayload("tu3fgxd45k", "arutjf9348", "Test1", "2026/08/15", "Premium", "Editor")

        assertThatThrownBy { adapter.findGroupOf(member1) }.isInstanceOf(GroupServiceContractException::class.java)
    }

    @Test
    fun `summary 응답의 멤버 ID 형식이 틀리면 사용자 오류가 아니라 GroupServiceContractException`() {
        every { client.getGroupSummaries(any()) } returns GroupSummaryListPayload(
            listOf(GroupSummaryPayload("arutjf9348", "Test1", listOf(GroupMemberPayload("NOT-VALID", "Editor")))),
        )

        assertThatThrownBy { adapter.findMemberships(listOf(member1)) }
            .isInstanceOf(GroupServiceContractException::class.java)
            .hasMessageContaining("NOT-VALID")
    }

    @Test
    fun `IOException 원인의 접근 오류도 재시도 대상 예외로 바꾼다`() {
        every { client.getMemberGroup(any()) } throws ResourceAccessException("refused", IOException("Connection refused"))

        assertThatThrownBy { adapter.findGroupOf(member1) }.isInstanceOf(GroupServiceUnavailableException::class.java)
    }
}
