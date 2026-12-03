package com.task.member.api

import com.task.member.application.port.GroupMembership
import com.task.member.application.port.GroupQueryPort
import com.task.member.application.port.GroupServiceContractException
import com.task.member.application.port.GroupServiceUnavailableException
import com.task.member.application.port.MemberGroup
import com.task.member.application.port.MemberListItem
import com.task.member.application.port.MemberProfile
import com.task.member.application.port.MemberReadPort
import com.task.member.application.port.SortDirection
import com.task.member.application.query.GetMemberDetailHandler
import com.task.member.application.query.GetMembersHandler
import com.task.member.domain.MemberId
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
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

/** Controller + Handler + 오류 처리를 함께 검증한다. 포트(DB·group-api)만 가짜로 바꾼다. */
@WebMvcTest(MemberQueryController::class)
@Import(MemberQueryControllerTest.Config::class)
class MemberQueryControllerTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val memberReadPort: MemberReadPort,
    @Autowired private val groupQueryPort: GroupQueryPort,
) {

    @TestConfiguration
    class Config {
        @Bean
        fun memberReadPort(): MemberReadPort = mockk()

        @Bean
        fun groupQueryPort(): GroupQueryPort = mockk()

        @Bean
        fun getMembersHandler(m: MemberReadPort, g: GroupQueryPort) = GetMembersHandler(m, g)

        @Bean
        fun getMemberDetailHandler(m: MemberReadPort, g: GroupQueryPort) = GetMemberDetailHandler(m, g)
    }

    private val user1 = MemberListItem(MemberId.of("tu3fgxd45k"), "user1")
    private val user2 = MemberListItem(MemberId.of("dj8fy4bewk"), "user2")
    private val joinedAt = Instant.parse("2026-08-15T13:00:00Z")

    @BeforeEach
    fun resetMocks() = clearMocks(memberReadPort, groupQueryPort)

    // ---------------------------------------------------------------- GET /api/members

    @Test
    fun `members - 기본값(page 0, size 20, name asc)으로 조회하고 명세 형식 + page 정보로 응답한다`() {
        every { memberReadPort.count() } returns 2
        every { memberReadPort.findPage(0, 20, SortDirection.ASC) } returns listOf(user1, user2)
        every { groupQueryPort.findMemberships(any()) } returns mapOf(user1.id to GroupMembership("Test1", "Editor"))

        mockMvc.get("/api/members").andExpect {
            status { isOk() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_JSON) }
            jsonPath("$.members.length()") { value(2) }
            jsonPath("$.members[0].id") { value("tu3fgxd45k") }
            jsonPath("$.members[0].name") { value("user1") }
            jsonPath("$.members[0].group") { value("Test1") }
            jsonPath("$.members[0].permission") { value("Editor") }
            jsonPath("$.members[1].group") { isEmpty() }
            jsonPath("$.members[1].permission") { isEmpty() }
            jsonPath("$.page.number") { value(0) }
            jsonPath("$.page.size") { value(20) }
            jsonPath("$.page.totalElements") { value(2) }
            jsonPath("$.page.totalPages") { value(1) }
        }
    }

    @ParameterizedTest
    @CsvSource("'name,DESC'", "'NAME,desc'", "' name , desc '")
    fun `members - sort 는 대소문자와 공백을 무시한다`(sort: String) {
        every { memberReadPort.count() } returns 0
        every { memberReadPort.findPage(0, 20, SortDirection.DESC) } returns emptyList()

        mockMvc.get("/api/members") { param("sort", sort) }.andExpect { status { isOk() } }
        verify { memberReadPort.findPage(0, 20, SortDirection.DESC) }
    }

    @ParameterizedTest
    @CsvSource(
        "page, -1",
        "page, abc",
        "size, 0",
        "size, 101",
        "sort, 'email,asc'",
        "sort, 'name,up'",
        "sort, 'name,asc,extra'",
    )
    fun `members - 잘못된 page·size·sort 는 400 INVALID_REQUEST`(name: String, value: String) {
        mockMvc.get("/api/members") { param(name, value) }.andExpectProblem(400, "INVALID_REQUEST")
        verify(exactly = 0) { memberReadPort.findPage(any(), any(), any()) }
    }

    @Test
    fun `members - group-api 장애면 503 GROUP_SERVICE_UNAVAILABLE`() {
        every { memberReadPort.count() } returns 1
        every { memberReadPort.findPage(any(), any(), any()) } returns listOf(user1)
        every { groupQueryPort.findMemberships(any()) } throws GroupServiceUnavailableException("down")

        mockMvc.get("/api/members").andExpectProblem(503, "GROUP_SERVICE_UNAVAILABLE")
    }

    @Test
    fun `members - group-api 계약 위반은 500 INTERNAL_ERROR`() {
        every { memberReadPort.count() } returns 1
        every { memberReadPort.findPage(any(), any(), any()) } returns listOf(user1)
        every { groupQueryPort.findMemberships(any()) } throws GroupServiceContractException("unexpected 400")

        mockMvc.get("/api/members").andExpectProblem(500, "INTERNAL_ERROR")
    }

    // ---------------------------------------------------------------- GET /api/member/{memberId}

    @Test
    fun `member - 명세 형식으로 상세를 응답한다`() {
        every { memberReadPort.findById(user1.id) } returns
            MemberProfile(user1.id, "user1", "user1@company.com", "seoul, gangnamgu", joinedAt)
        every { groupQueryPort.findGroupOf(user1.id) } returns MemberGroup("arutjf9348", "Test1", joinedAt, "Premium", "Editor")

        mockMvc.get("/api/member/tu3fgxd45k").andExpect {
            status { isOk() }
            jsonPath("$.id") { value("tu3fgxd45k") }
            jsonPath("$.name") { value("user1") }
            jsonPath("$.email") { value("user1@company.com") }
            jsonPath("$.address") { value("seoul, gangnamgu") }
            jsonPath("$.registeredDate") { value("2026-08-15 13:00") }
            jsonPath("$.group.id") { value("arutjf9348") }
            jsonPath("$.group.name") { value("Test1") }
            jsonPath("$.group.registeredDate") { value("2026-08-15 13:00") }
            jsonPath("$.group.pricing") { value("Premium") }
            jsonPath("$.group.permission") { value("Editor") }
        }
    }

    @Test
    fun `member - 그룹 미소속이면 group 은 null`() {
        every { memberReadPort.findById(user1.id) } returns
            MemberProfile(user1.id, "user1", "user1@company.com", null, joinedAt)
        every { groupQueryPort.findGroupOf(user1.id) } returns null

        mockMvc.get("/api/member/tu3fgxd45k").andExpect {
            status { isOk() }
            jsonPath("$.group") { isEmpty() }
            jsonPath("$.address") { isEmpty() }
        }
    }

    @Test
    fun `member - 없는 멤버는 404 MEMBER_NOT_FOUND`() {
        every { memberReadPort.findById(any()) } returns null

        mockMvc.get("/api/member/zzzzzzzzz0").andExpectProblem(404, "MEMBER_NOT_FOUND")
    }

    @Test
    fun `member - 형식이 잘못된 ID 는 400 INVALID_MEMBER_ID`() {
        mockMvc.get("/api/member/NOT-VALID").andExpectProblem(400, "INVALID_MEMBER_ID")
        verify(exactly = 0) { memberReadPort.findById(any()) }
    }

    @Test
    fun `member - group-api 장애면 503 GROUP_SERVICE_UNAVAILABLE`() {
        every { memberReadPort.findById(user1.id) } returns
            MemberProfile(user1.id, "user1", "user1@company.com", null, joinedAt)
        every { groupQueryPort.findGroupOf(user1.id) } throws GroupServiceUnavailableException("timeout")

        mockMvc.get("/api/member/tu3fgxd45k").andExpectProblem(503, "GROUP_SERVICE_UNAVAILABLE")
    }

    private fun ResultActionsDsl.andExpectProblem(status: Int, code: String): ResultActionsDsl = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.status") { value(status) }
        jsonPath("$.code") { value(code) }
        jsonPath("$.instance") { exists() }
    }
}
