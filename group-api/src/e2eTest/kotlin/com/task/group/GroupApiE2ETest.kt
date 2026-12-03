package com.task.group

import com.task.group.SeedData.GROUP_1_ID
import com.task.group.SeedData.GROUP_1_NAME
import com.task.group.SeedData.GROUP_1_SIZE
import com.task.group.SeedData.GROUP_2_ADMIN
import com.task.group.SeedData.GROUP_2_ID
import com.task.group.SeedData.GROUP_2_NAME
import com.task.group.SeedData.GROUP_2_SIZE
import com.task.group.SeedData.SPEC_MEMBER_1
import com.task.group.SeedData.SPEC_MEMBER_2
import com.task.group.SeedData.UNGROUPED
import com.task.group.SeedData.UNKNOWN
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient

/**
 * 앱을 실제로 띄워 HTTP 로 호출한다. DB 는 infra/test.sh 가 띄운 테스트 전용 Postgres 이고,
 * Flyway 가 스키마와 더미 데이터(그룹 10개, 소속 95명)를 넣는다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GroupApiE2ETest {

    @LocalServerPort
    private var port: Int = 0

    private lateinit var client: RestTestClient

    @BeforeEach
    fun setUp() {
        client = RestTestClient.bindToServer().baseUrl("http://localhost:$port").build()
    }

    @Nested
    inner class `GET api-groups-summary` {

        @Test
        fun `여러 그룹에 걸친 멤버들의 그룹 요약을 그룹 이름 순으로 반환한다`() {
            client.get().uri("/api/groups/summary?memberIds={ids}", "$GROUP_2_ADMIN,$SPEC_MEMBER_2,$SPEC_MEMBER_1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.groups.length()").isEqualTo(2)
                .jsonPath("$.groups[0].groupId").isEqualTo(GROUP_1_ID)
                .jsonPath("$.groups[0].groupName").isEqualTo(GROUP_1_NAME)
                .jsonPath("$.groups[0].totalMemberCount").isEqualTo(GROUP_1_SIZE)
                .jsonPath("$.groups[0].members.length()").isEqualTo(2)
                .jsonPath("$.groups[0].members[?(@.memberId == '$SPEC_MEMBER_1')].permission").isEqualTo(listOf("Editor"))
                .jsonPath("$.groups[0].members[?(@.memberId == '$SPEC_MEMBER_2')].permission").isEqualTo(listOf("Viewer"))
                .jsonPath("$.groups[1].groupId").isEqualTo(GROUP_2_ID)
                .jsonPath("$.groups[1].groupName").isEqualTo(GROUP_2_NAME)
                .jsonPath("$.groups[1].totalMemberCount").isEqualTo(GROUP_2_SIZE)
                .jsonPath("$.groups[1].members[0].memberId").isEqualTo(GROUP_2_ADMIN)
                .jsonPath("$.groups[1].members[0].permission").isEqualTo("Admin")
        }

        @Test
        fun `반복 파라미터와 중복 ID 를 하나로 합친다`() {
            client.get().uri("/api/groups/summary?memberIds={a}&memberIds={a}", SPEC_MEMBER_1, SPEC_MEMBER_1)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.groups.length()").isEqualTo(1)
                .jsonPath("$.groups[0].members.length()").isEqualTo(1)
        }

        @Test
        fun `소속 그룹이 없는 멤버와 없는 ID 는 결과에서 빠진다`() {
            client.get().uri("/api/groups/summary?memberIds={ids}", (UNGROUPED + UNKNOWN).joinToString(","))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.groups.length()").isEqualTo(0)
        }

        @Test
        fun `memberIds 가 없으면 400 INVALID_REQUEST`() {
            client.get().uri("/api/groups/summary").exchange().expectProblem(400, "INVALID_REQUEST")
        }

        @Test
        fun `형식이 잘못된 ID 가 있으면 400 INVALID_MEMBER_ID`() {
            client.get().uri("/api/groups/summary?memberIds={ids}", "$SPEC_MEMBER_1,NOT-VALID")
                .exchange()
                .expectProblem(400, "INVALID_MEMBER_ID")
        }

        @Test
        fun `100개를 넘으면 400 INVALID_REQUEST`() {
            val ids = (0..100).joinToString(",") { "m%09d".format(it) }

            client.get().uri("/api/groups/summary?memberIds={ids}", ids).exchange().expectProblem(400, "INVALID_REQUEST")
        }
    }

    @Nested
    inner class `GET api-group` {

        @Test
        fun `명세 예시 멤버의 소속 그룹 상세를 반환한다`() {
            client.get().uri("/api/group?memberId={id}", SPEC_MEMBER_1)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.memberId").isEqualTo(SPEC_MEMBER_1)
                .jsonPath("$.groupId").isEqualTo(GROUP_1_ID)
                .jsonPath("$.groupName").isEqualTo(GROUP_1_NAME)
                .jsonPath("$.registeredDate").isEqualTo("2026-08-15 13:00")
                .jsonPath("$.pricing").isEqualTo("Premium")
                .jsonPath("$.permission").isEqualTo("Editor")
        }

        @Test
        fun `소속 그룹이 없는 멤버는 404 MEMBER_GROUP_NOT_FOUND`() {
            client.get().uri("/api/group?memberId={id}", UNGROUPED.first())
                .exchange()
                .expectProblem(404, "MEMBER_GROUP_NOT_FOUND")
        }

        @Test
        fun `없는 멤버 ID 도 404 MEMBER_GROUP_NOT_FOUND`() {
            client.get().uri("/api/group?memberId={id}", UNKNOWN).exchange().expectProblem(404, "MEMBER_GROUP_NOT_FOUND")
        }

        @Test
        fun `형식이 잘못된 ID 면 400 INVALID_MEMBER_ID`() {
            client.get().uri("/api/group?memberId={id}", "ABC").exchange().expectProblem(400, "INVALID_MEMBER_ID")
        }

        @Test
        fun `memberId 가 없으면 400 INVALID_REQUEST`() {
            client.get().uri("/api/group").exchange().expectProblem(400, "INVALID_REQUEST")
        }
    }

    @Nested
    inner class `운영 엔드포인트` {

        @Test
        fun `없는 경로는 404 NOT_FOUND`() {
            client.get().uri("/api/unknown").exchange().expectProblem(404, "NOT_FOUND")
        }

        @Test
        fun `허용하지 않는 메서드는 405 METHOD_NOT_ALLOWED`() {
            client.post().uri("/api/group?memberId={id}", SPEC_MEMBER_1).exchange().expectProblem(405, "METHOD_NOT_ALLOWED")
        }

        @Test
        fun `health 는 UP 이다`() {
            client.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP")
        }

        @Test
        fun `OpenAPI 문서에 두 API 가 있다`() {
            client.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.paths['/api/groups/summary'].get").exists()
                .jsonPath("$.paths['/api/group'].get").exists()
        }

        @Test
        fun `Swagger UI 를 제공한다`() {
            client.get().uri("/swagger-ui/index.html").exchange().expectStatus().isOk()
        }
    }

    private fun RestTestClient.ResponseSpec.expectProblem(status: Int, code: String) {
        expectStatus().isEqualTo(status)
            .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
            .expectBody()
            .jsonPath("$.status").isEqualTo(status)
            .jsonPath("$.code").isEqualTo(code)
            .jsonPath("$.instance").exists()
    }
}
