package com.task.member.application.query

import com.task.member.application.port.GroupMembership
import com.task.member.application.port.GroupQueryPort
import com.task.member.application.port.GroupServiceUnavailableException
import com.task.member.application.port.MemberListItem
import com.task.member.application.port.MemberReadPort
import com.task.member.application.port.SortDirection
import com.task.member.domain.MemberId
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class GetMembersHandlerTest {

    private val memberReadPort = mockk<MemberReadPort>()
    private val groupQueryPort = mockk<GroupQueryPort>()
    private val handler = GetMembersHandler(memberReadPort, groupQueryPort)

    private val alice = MemberListItem(MemberId.of("aaaaaaaaa1"), "Alice")
    private val bob = MemberListItem(MemberId.of("bbbbbbbbb2"), "Bob")

    @Test
    fun `멤버 페이지에 그룹 이름과 권한을 붙이고, 미소속 멤버는 null 로 둔다`() {
        every { memberReadPort.count() } returns 42
        every { memberReadPort.findPage(20, 20, SortDirection.ASC) } returns listOf(alice, bob)
        every { groupQueryPort.findMemberships(listOf(alice.id, bob.id)) } returns
            mapOf(alice.id to GroupMembership("Test1", "Editor"))

        val view = handler.handle(GetMembersQuery(page = 1, size = 20, direction = SortDirection.ASC))

        assertThat(view.members).containsExactly(
            MemberSummaryView(alice.id, "Alice", "Test1", "Editor"),
            MemberSummaryView(bob.id, "Bob", null, null),
        )
        assertThat(view.page).isEqualTo(1)
        assertThat(view.size).isEqualTo(20)
        assertThat(view.totalElements).isEqualTo(42)
        assertThat(view.totalPages).isEqualTo(3)
    }

    @Test
    fun `group-api 는 페이지당 한 번만 호출한다`() {
        every { memberReadPort.count() } returns 2
        every { memberReadPort.findPage(any(), any(), any()) } returns listOf(alice, bob)
        every { groupQueryPort.findMemberships(any()) } returns emptyMap()

        handler.handle(GetMembersQuery(0, 20, SortDirection.DESC))

        verify(exactly = 1) { groupQueryPort.findMemberships(any()) }
    }

    @Test
    fun `범위를 넘은 페이지는 빈 목록이며 group-api 를 호출하지 않는다`() {
        every { memberReadPort.count() } returns 100
        every { memberReadPort.findPage(any(), any(), any()) } returns emptyList()

        val view = handler.handle(GetMembersQuery(page = 9, size = 20, direction = SortDirection.ASC))

        assertThat(view.members).isEmpty()
        assertThat(view.totalPages).isEqualTo(5)
        verify(exactly = 0) { groupQueryPort.findMemberships(any()) }
    }

    @Test
    fun `group-api 장애는 그대로 전파한다 (부분 응답을 만들지 않는다)`() {
        every { memberReadPort.count() } returns 2
        every { memberReadPort.findPage(any(), any(), any()) } returns listOf(alice)
        every { groupQueryPort.findMemberships(any()) } throws GroupServiceUnavailableException("down")

        assertThatThrownBy { handler.handle(GetMembersQuery(0, 20, SortDirection.ASC)) }
            .isInstanceOf(GroupServiceUnavailableException::class.java)
    }

    @ParameterizedTest
    @CsvSource("-1, 20", "0, 0", "0, 101")
    fun `page 와 size 가 범위를 벗어나면 Query 를 만들 수 없다`(page: Int, size: Int) {
        assertThatThrownBy { GetMembersQuery(page, size, SortDirection.ASC) }
            .isInstanceOf(InvalidQueryException::class.java)
    }

    @Test
    fun `offset 은 큰 page 에서도 넘치지 않는다`() {
        assertThat(GetMembersQuery(Int.MAX_VALUE, 100, SortDirection.ASC).offset).isEqualTo(Int.MAX_VALUE.toLong() * 100)
    }
}
