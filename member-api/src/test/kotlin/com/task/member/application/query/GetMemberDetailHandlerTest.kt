package com.task.member.application.query

import com.task.member.application.port.GroupQueryPort
import com.task.member.application.port.GroupServiceUnavailableException
import com.task.member.application.port.MemberGroup
import com.task.member.application.port.MemberProfile
import com.task.member.application.port.MemberReadPort
import com.task.member.domain.MemberId
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant

class GetMemberDetailHandlerTest {

    private val memberReadPort = mockk<MemberReadPort>()
    private val groupQueryPort = mockk<GroupQueryPort>()
    private val handler = GetMemberDetailHandler(memberReadPort, groupQueryPort)

    private val memberId = MemberId.of("tu3fgxd45k")
    private val joinedAt = Instant.parse("2026-08-15T13:00:00Z")
    private val profile = MemberProfile(memberId, "user1", "user1@company.com", "seoul, gangnamgu", joinedAt)

    @Test
    fun `멤버 기본 정보와 소속 그룹 상세를 합친다`() {
        every { memberReadPort.findById(memberId) } returns profile
        every { groupQueryPort.findGroupOf(memberId) } returns
            MemberGroup("arutjf9348", "Test1", joinedAt, "Premium", "Editor")

        val view = handler.handle(GetMemberDetailQuery(memberId))

        assertThat(view).isEqualTo(
            MemberDetailView(
                id = memberId,
                name = "user1",
                email = "user1@company.com",
                address = "seoul, gangnamgu",
                registeredAt = joinedAt,
                group = MemberGroupView("arutjf9348", "Test1", joinedAt, "Premium", "Editor"),
            ),
        )
    }

    @Test
    fun `그룹 미소속이면 group 은 null 이다`() {
        every { memberReadPort.findById(memberId) } returns profile
        every { groupQueryPort.findGroupOf(memberId) } returns null

        assertThat(handler.handle(GetMemberDetailQuery(memberId)).group).isNull()
    }

    @Test
    fun `멤버가 없으면 MemberNotFoundException 이 발생하고 group-api 를 호출하지 않는다`() {
        every { memberReadPort.findById(memberId) } returns null

        assertThatThrownBy { handler.handle(GetMemberDetailQuery(memberId)) }
            .isInstanceOf(MemberNotFoundException::class.java)
        verify(exactly = 0) { groupQueryPort.findGroupOf(any()) }
    }

    @Test
    fun `group-api 장애는 그대로 전파한다`() {
        every { memberReadPort.findById(memberId) } returns profile
        every { groupQueryPort.findGroupOf(memberId) } throws GroupServiceUnavailableException("down")

        assertThatThrownBy { handler.handle(GetMemberDetailQuery(memberId)) }
            .isInstanceOf(GroupServiceUnavailableException::class.java)
    }
}
