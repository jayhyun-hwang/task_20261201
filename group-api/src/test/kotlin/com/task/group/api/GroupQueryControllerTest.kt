package com.task.group.api

import com.task.group.application.port.GroupReadPort
import com.task.group.application.query.GetGroupSummariesHandler
import com.task.group.application.query.GetMemberGroupHandler
import com.task.group.application.query.GroupMemberView
import com.task.group.application.query.GroupSummaryView
import com.task.group.application.query.MemberGroupView
import com.task.group.domain.MemberId
import com.task.group.domain.Permission
import com.task.group.domain.Pricing
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import java.time.Instant

/** Controller + Handler + 오류 처리를 함께 검증한다. 저장소 포트만 가짜로 바꾼다. */
@WebMvcTest(GroupQueryController::class)
@Import(GroupQueryControllerTest.Config::class)
class GroupQueryControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val port: GroupReadPort,
) {

    @TestConfiguration
    class Config {
        @Bean
        fun groupReadPort(): GroupReadPort = mockk()

        @Bean
        fun getGroupSummariesHandler(port: GroupReadPort) = GetGroupSummariesHandler(port)

        @Bean
        fun getMemberGroupHandler(port: GroupReadPort) = GetMemberGroupHandler(port)
    }

    private val member1 = MemberId.of("tu3fgxd45k")
    private val member2 = MemberId.of("dj8fy4bewk")

    @BeforeEach
    fun resetMocks() = clearMocks(port)

    // ---------------------------------------------------------------- GET /api/groups/summary

    @Test
    fun `summary - 쉼표로 구분한 멤버 ID 로 그룹 요약을 반환한다`() {
        every { port.findSummariesByMemberIds(setOf(member1, member2)) } returns listOf(
            GroupSummaryView(
                groupId = "arutjf9348",
                groupName = "Test1",
                totalMemberCount = 15,
                members = listOf(GroupMemberView(member1, Permission.EDITOR), GroupMemberView(member2, Permission.VIEWER)),
            ),
        )

        mockMvc.get("/api/groups/summary") { param("memberIds", "tu3fgxd45k,dj8fy4bewk") }
            .andExpect {
                status { isOk() }
                content { contentTypeCompatibleWith(MediaType.APPLICATION_JSON) }
                jsonPath("$.groups.length()") { value(1) }
                jsonPath("$.groups[0].groupId") { value("arutjf9348") }
                jsonPath("$.groups[0].groupName") { value("Test1") }
                jsonPath("$.groups[0].totalMemberCount") { value(15) }
                jsonPath("$.groups[0].members[0].memberId") { value("tu3fgxd45k") }
                jsonPath("$.groups[0].members[0].permission") { value("Editor") }
                jsonPath("$.groups[0].members[1].permission") { value("Viewer") }
            }
    }

    @Test
    fun `summary - 반복 파라미터와 중복 ID 를 하나로 합친다`() {
        every { port.findSummariesByMemberIds(any()) } returns emptyList()

        mockMvc.get("/api/groups/summary") { param("memberIds", "tu3fgxd45k", "dj8fy4bewk", "tu3fgxd45k") }
            .andExpect {
                status { isOk() }
                jsonPath("$.groups.length()") { value(0) }
            }

        verify(exactly = 1) { port.findSummariesByMemberIds(setOf(member1, member2)) }
    }

    @Test
    fun `summary - memberIds 가 없으면 400 INVALID_REQUEST`() {
        mockMvc.get("/api/groups/summary").andExpectProblem(400, "INVALID_REQUEST")
    }

    @Test
    fun `summary - memberIds 가 빈 값이면 400 INVALID_REQUEST`() {
        mockMvc.get("/api/groups/summary") { param("memberIds", " , ") }.andExpectProblem(400, "INVALID_REQUEST")
    }

    @Test
    fun `summary - 형식이 잘못된 ID 가 있으면 400 INVALID_MEMBER_ID`() {
        mockMvc.get("/api/groups/summary") { param("memberIds", "tu3fgxd45k,INVALID") }
            .andExpectProblem(400, "INVALID_MEMBER_ID")
        verify(exactly = 0) { port.findSummariesByMemberIds(any()) }
    }

    @Test
    fun `summary - 100개를 넘으면 400 INVALID_REQUEST`() {
        val ids = (0..100).joinToString(",") { "m%09d".format(it) }

        mockMvc.get("/api/groups/summary") { param("memberIds", ids) }.andExpectProblem(400, "INVALID_REQUEST")
        verify(exactly = 0) { port.findSummariesByMemberIds(any()) }
    }

    // ---------------------------------------------------------------- GET /api/group

    @Test
    fun `group - 소속 그룹 상세를 명세 형식으로 반환한다`() {
        every { port.findMemberGroup(member1) } returns MemberGroupView(
            memberId = member1,
            groupId = "arutjf9348",
            groupName = "Test1",
            registeredAt = Instant.parse("2026-08-15T13:00:59Z"),
            pricing = Pricing.PREMIUM,
            permission = Permission.EDITOR,
        )

        mockMvc.get("/api/group") { param("memberId", "tu3fgxd45k") }
            .andExpect {
                status { isOk() }
                jsonPath("$.memberId") { value("tu3fgxd45k") }
                jsonPath("$.groupId") { value("arutjf9348") }
                jsonPath("$.groupName") { value("Test1") }
                jsonPath("$.registeredDate") { value("2026-08-15 13:00") }
                jsonPath("$.pricing") { value("Premium") }
                jsonPath("$.permission") { value("Editor") }
            }
    }

    @Test
    fun `group - 소속 그룹이 없으면 404 MEMBER_GROUP_NOT_FOUND`() {
        every { port.findMemberGroup(member1) } returns null

        mockMvc.get("/api/group") { param("memberId", "tu3fgxd45k") }
            .andExpectProblem(404, "MEMBER_GROUP_NOT_FOUND")
    }

    @Test
    fun `group - 형식이 잘못된 ID 면 400 INVALID_MEMBER_ID`() {
        mockMvc.get("/api/group") { param("memberId", "bad-id") }.andExpectProblem(400, "INVALID_MEMBER_ID")
    }

    @Test
    fun `group - memberId 가 없으면 400 INVALID_REQUEST`() {
        mockMvc.get("/api/group").andExpectProblem(400, "INVALID_REQUEST")
    }

    @Test
    fun `예상하지 못한 오류는 500 INTERNAL_ERROR 로 감싸고 내부 메시지를 노출하지 않는다`() {
        every { port.findMemberGroup(member1) } throws IllegalStateException("db password=secret")

        mockMvc.get("/api/group") { param("memberId", "tu3fgxd45k") }
            .andExpectProblem(500, "INTERNAL_ERROR")
            .andExpect { jsonPath("$.detail") { value("Unexpected error occurred.") } }
    }

    private fun ResultActionsDsl.andExpectProblem(status: Int, code: String): ResultActionsDsl = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.status") { value(status) }
        jsonPath("$.code") { value(code) }
        jsonPath("$.instance") { exists() }
    }
}
