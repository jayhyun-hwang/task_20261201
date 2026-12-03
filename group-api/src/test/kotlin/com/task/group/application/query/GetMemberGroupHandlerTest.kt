package com.task.group.application.query

import com.task.group.application.port.GroupReadPort
import com.task.group.domain.MemberId
import com.task.group.domain.Permission
import com.task.group.domain.Pricing
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant

class GetMemberGroupHandlerTest {

    private val port = mockk<GroupReadPort>()
    private val handler = GetMemberGroupHandler(port)
    private val memberId = MemberId.of("tu3fgxd45k")

    @Test
    fun `소속 그룹 상세를 반환한다`() {
        val view = MemberGroupView(
            memberId = memberId,
            groupId = "arutjf9348",
            groupName = "Test1",
            registeredAt = Instant.parse("2026-08-15T13:00:00Z"),
            pricing = Pricing.PREMIUM,
            permission = Permission.EDITOR,
        )
        every { port.findMemberGroup(memberId) } returns view

        assertThat(handler.handle(GetMemberGroupQuery(memberId))).isEqualTo(view)
    }

    @Test
    fun `소속 그룹이 없으면 MemberGroupNotFoundException 이 발생한다`() {
        every { port.findMemberGroup(memberId) } returns null

        assertThatThrownBy { handler.handle(GetMemberGroupQuery(memberId)) }
            .isInstanceOf(MemberGroupNotFoundException::class.java)
            .hasMessageContaining("tu3fgxd45k")
    }
}
