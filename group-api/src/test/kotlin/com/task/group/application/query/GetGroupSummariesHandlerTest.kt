package com.task.group.application.query

import com.task.group.application.port.GroupReadPort
import com.task.group.domain.MemberId
import com.task.group.domain.Permission
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class GetGroupSummariesHandlerTest {

    private val port = mockk<GroupReadPort>()
    private val handler = GetGroupSummariesHandler(port)

    private val member1 = MemberId.of("tu3fgxd45k")
    private val member2 = MemberId.of("dj8fy4bewk")

    @Test
    fun `포트가 돌려준 그룹 요약을 그대로 반환한다`() {
        val summary = GroupSummaryView(
            groupId = "arutjf9348",
            groupName = "Test1",
            totalMemberCount = 15,
            members = listOf(GroupMemberView(member1, Permission.EDITOR), GroupMemberView(member2, Permission.VIEWER)),
        )
        every { port.findSummariesByMemberIds(setOf(member1, member2)) } returns listOf(summary)

        val result = handler.handle(GetGroupSummariesQuery(setOf(member1, member2)))

        assertThat(result).containsExactly(summary)
    }

    @Test
    fun `소속 그룹이 없으면 빈 목록을 반환한다`() {
        every { port.findSummariesByMemberIds(any()) } returns emptyList()

        assertThat(handler.handle(GetGroupSummariesQuery(setOf(member1)))).isEmpty()
    }

    @Test
    fun `memberIds 가 비어 있으면 Query 를 만들 수 없다`() {
        assertThatThrownBy { GetGroupSummariesQuery(emptySet()) }
            .isInstanceOf(InvalidQueryException::class.java)
        verify(exactly = 0) { port.findSummariesByMemberIds(any()) }
    }

    @Test
    fun `memberIds 는 최대 100개까지 허용한다`() {
        val hundred = (0 until 100).map { MemberId.of("m%09d".format(it)) }.toSet()

        assertThat(GetGroupSummariesQuery(hundred).memberIds).hasSize(100)
        assertThatThrownBy { GetGroupSummariesQuery(hundred + MemberId.of("m999999999")) }
            .isInstanceOf(InvalidQueryException::class.java)
            .hasMessageContaining("100")
    }
}
