package com.task.member

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.containing
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.havingExactly
import com.github.tomakehurst.wiremock.client.WireMock.matching
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.options
import com.github.tomakehurst.wiremock.http.Fault
import com.task.member.SeedData.FIRST_DESC
import com.task.member.SeedData.FIRST_THREE_ASC
import com.task.member.SeedData.SAME_NAME_IDS
import com.task.member.SeedData.SPEC_MEMBER_ADDRESS
import com.task.member.SeedData.SPEC_MEMBER_EMAIL
import com.task.member.SeedData.SPEC_MEMBER_ID
import com.task.member.SeedData.SPEC_MEMBER_NAME
import com.task.member.SeedData.TOTAL_MEMBERS
import com.task.member.SeedData.UNKNOWN
import com.jayway.jsonpath.JsonPath
import com.task.member.api.MemberListResponse
import com.task.member.api.TRACE_ID_HEADER
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import java.nio.file.Files

/**
 * 앱을 실제로 띄워 HTTP 로 호출한다.
 * - member-db: infra/test.sh 가 띄운 테스트 전용 Postgres (Flyway 가 스키마·더미 데이터 100명을 넣는다)
 * - group-api: WireMock 으로 대체해 성공 응답과 장애(5xx·타임아웃·연결 끊김·계약 위반)를 재현한다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MemberApiE2ETest {

    companion object {
        private val groupApi = WireMockServer(options().dynamicPort()).apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun groupApiProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.http.serviceclient.group-api.base-url") { groupApi.baseUrl() }
            registry.add("spring.http.serviceclient.group-api.read-timeout") { "500ms" }
        }

        @JvmStatic
        @AfterAll
        fun stopGroupApi() = groupApi.stop()
    }

    @LocalServerPort
    private var port: Int = 0

    private lateinit var client: RestTestClient

    @BeforeEach
    fun setUp() {
        groupApi.resetAll()
        client = RestTestClient.bindToServer().baseUrl("http://localhost:$port").build()
    }

    @Nested
    inner class `GET api-members` {

        @Test
        fun `기본값으로 첫 페이지 20명과 페이징 정보를 반환한다`() {
            stubSummary("""{"groups": []}""")

            client.get().uri("/api/members").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.members.length()").isEqualTo(20)
                .jsonPath("$.page.number").isEqualTo(0)
                .jsonPath("$.page.size").isEqualTo(20)
                .jsonPath("$.page.totalElements").isEqualTo(TOTAL_MEMBERS)
                .jsonPath("$.page.totalPages").isEqualTo(5)
        }

        @Test
        fun `페이지의 멤버 ID 로 group-api 를 한 번 호출해 그룹 이름·권한을 붙인다`() {
            stubSummary(
                """
                {"groups": [
                  {"groupId": "kpavihwguc", "groupName": "Test2", "totalMemberCount": 13,
                   "members": [{"memberId": "${FIRST_THREE_ASC[0]}", "permission": "Admin"}]},
                  {"groupId": "arutjf9348", "groupName": "Test1", "totalMemberCount": 15,
                   "members": [{"memberId": "${FIRST_THREE_ASC[1]}", "permission": "Editor"}]}
                ]}
                """,
            )

            client.get().uri("/api/members?size=3").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.members[0].id").isEqualTo(FIRST_THREE_ASC[0])
                .jsonPath("$.members[0].name").isEqualTo("Aiden Ahn")
                .jsonPath("$.members[0].group").isEqualTo("Test2")
                .jsonPath("$.members[0].permission").isEqualTo("Admin")
                .jsonPath("$.members[1].group").isEqualTo("Test1")
                .jsonPath("$.members[1].permission").isEqualTo("Editor")
                .jsonPath("$.members[2].id").isEqualTo(FIRST_THREE_ASC[2])
                .jsonPath("$.members[2].group").isEmpty()
                .jsonPath("$.members[2].permission").isEmpty()

            groupApi.verify(
                1,
                getRequestedFor(urlPathEqualTo("/api/groups/summary"))
                    .withQueryParam("memberIds", havingExactly(*FIRST_THREE_ASC.toTypedArray())),
            )
        }

        @Test
        fun `이름 오름차순, 동명이인은 ID 순으로 정렬한다`() {
            stubSummary("""{"groups": []}""")

            val members = fetchAll("name,asc")

            assertThat(members).hasSize(TOTAL_MEMBERS)
            assertThat(members).isEqualTo(members.sortedWith(compareBy({ it.name }, { it.id })))
            assertThat(members.filter { it.id in SAME_NAME_IDS }.map { it.id }).isEqualTo(SAME_NAME_IDS)
        }

        @Test
        fun `이름 내림차순으로 정렬한다`() {
            stubSummary("""{"groups": []}""")

            val members = fetchAll("name,desc")

            assertThat(members.first().id).isEqualTo(FIRST_DESC)
            assertThat(members).isEqualTo(members.sortedWith(compareBy({ it.name }, { it.id })).reversed())
        }

        @Test
        fun `범위를 넘은 페이지는 빈 목록이고 group-api 를 호출하지 않는다`() {
            client.get().uri("/api/members?page=5&size=20").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.members.length()").isEqualTo(0)
                .jsonPath("$.page.totalElements").isEqualTo(TOTAL_MEMBERS)

            groupApi.verify(0, getRequestedFor(urlPathEqualTo("/api/groups/summary")))
        }

        @Test
        fun `정렬 키가 name 이 아니면 400 INVALID_REQUEST`() {
            client.get().uri("/api/members?sort=email,asc").exchange().expectProblem(400, "INVALID_REQUEST")
        }

        @Test
        fun `size 가 100 을 넘으면 400 INVALID_REQUEST`() {
            client.get().uri("/api/members?size=101").exchange().expectProblem(400, "INVALID_REQUEST")
        }

        @Test
        fun `group-api 가 5xx 면 1회 재시도 후 503 GROUP_SERVICE_UNAVAILABLE`() {
            groupApi.stubFor(get(urlPathEqualTo("/api/groups/summary")).willReturn(aResponse().withStatus(500)))

            client.get().uri("/api/members").exchange().expectProblem(503, "GROUP_SERVICE_UNAVAILABLE")

            groupApi.verify(2, getRequestedFor(urlPathEqualTo("/api/groups/summary")))
        }

        @Test
        fun `group-api 응답이 읽기 타임아웃을 넘으면 503 GROUP_SERVICE_UNAVAILABLE`() {
            groupApi.stubFor(
                get(urlPathEqualTo("/api/groups/summary")).willReturn(okJson("""{"groups": []}""").withFixedDelay(1_500)),
            )

            client.get().uri("/api/members").exchange().expectProblem(503, "GROUP_SERVICE_UNAVAILABLE")
        }

        @Test
        fun `group-api 가 예상하지 못한 4xx 를 반환하면 재시도 없이 500 INTERNAL_ERROR`() {
            groupApi.stubFor(get(urlPathEqualTo("/api/groups/summary")).willReturn(aResponse().withStatus(400)))

            client.get().uri("/api/members").exchange().expectProblem(500, "INTERNAL_ERROR")

            groupApi.verify(1, getRequestedFor(urlPathEqualTo("/api/groups/summary")))
        }

        @Test
        fun `group-api 가 형식이 틀린 멤버 ID 를 반환하면 재시도 없이 500 INTERNAL_ERROR`() {
            stubSummary(
                """
                {"groups": [
                  {"groupId": "arutjf9348", "groupName": "Test1", "totalMemberCount": 15,
                   "members": [{"memberId": "NOT-VALID", "permission": "Editor"}]}
                ]}
                """,
            )

            client.get().uri("/api/members").exchange().expectProblem(500, "INTERNAL_ERROR")

            groupApi.verify(1, getRequestedFor(urlPathEqualTo("/api/groups/summary")))
        }

        private fun fetchAll(sort: String): List<Member> =
            client.get().uri("/api/members?size=100&sort={sort}", sort).exchange()
                .expectStatus().isOk()
                .expectBody(MemberListResponse::class.java)
                .returnResult().responseBody!!
                .members.map { Member(it.id, it.name) }
    }

    @Nested
    inner class `GET api-member-{memberId}` {

        @Test
        fun `명세 예시 멤버의 기본 정보와 소속 그룹 상세를 반환한다`() {
            groupApi.stubFor(
                get(urlPathEqualTo("/api/group")).withQueryParam("memberId", equalTo(SPEC_MEMBER_ID)).willReturn(
                    okJson(
                        """
                        {"memberId": "$SPEC_MEMBER_ID", "groupId": "arutjf9348", "groupName": "Test1",
                         "registeredDate": "2026-08-15 13:00", "pricing": "Premium", "permission": "Editor"}
                        """,
                    ),
                ),
            )

            client.get().uri("/api/member/{id}", SPEC_MEMBER_ID).exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.id").isEqualTo(SPEC_MEMBER_ID)
                .jsonPath("$.name").isEqualTo(SPEC_MEMBER_NAME)
                .jsonPath("$.email").isEqualTo(SPEC_MEMBER_EMAIL)
                .jsonPath("$.address").isEqualTo(SPEC_MEMBER_ADDRESS)
                .jsonPath("$.registeredDate").isEqualTo("2026-08-15 13:00")
                .jsonPath("$.group.id").isEqualTo("arutjf9348")
                .jsonPath("$.group.name").isEqualTo("Test1")
                .jsonPath("$.group.registeredDate").isEqualTo("2026-08-15 13:00")
                .jsonPath("$.group.pricing").isEqualTo("Premium")
                .jsonPath("$.group.permission").isEqualTo("Editor")
        }

        @Test
        fun `group-api 가 MEMBER_GROUP_NOT_FOUND 면 group 은 null 이다`() {
            groupApi.stubFor(
                get(urlPathEqualTo("/api/group")).willReturn(
                    aResponse().withStatus(404).withHeader("Content-Type", "application/problem+json").withBody(
                        """{"title": "Not Found", "status": 404, "code": "MEMBER_GROUP_NOT_FOUND"}""",
                    ),
                ),
            )

            client.get().uri("/api/member/{id}", SPEC_MEMBER_ID).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(SPEC_MEMBER_ID)
                .jsonPath("$.group").isEmpty()

            groupApi.verify(1, getRequestedFor(urlPathEqualTo("/api/group")))
        }

        @Test
        fun `없는 멤버는 404 MEMBER_NOT_FOUND 이고 group-api 를 호출하지 않는다`() {
            client.get().uri("/api/member/{id}", UNKNOWN).exchange().expectProblem(404, "MEMBER_NOT_FOUND")

            groupApi.verify(0, getRequestedFor(urlPathEqualTo("/api/group")))
        }

        @Test
        fun `형식이 잘못된 ID 는 400 INVALID_MEMBER_ID`() {
            client.get().uri("/api/member/{id}", "Not_Valid").exchange().expectProblem(400, "INVALID_MEMBER_ID")
        }

        @Test
        fun `group-api 연결이 끊기면 1회 재시도 후 503 GROUP_SERVICE_UNAVAILABLE`() {
            groupApi.stubFor(get(urlPathEqualTo("/api/group")).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)))

            client.get().uri("/api/member/{id}", SPEC_MEMBER_ID).exchange().expectProblem(503, "GROUP_SERVICE_UNAVAILABLE")

            groupApi.verify(2, getRequestedFor(urlPathEqualTo("/api/group")))
        }

        @Test
        fun `code 없는 404(계약 위반)는 미소속으로 보지 않고 500 INTERNAL_ERROR`() {
            groupApi.stubFor(get(urlPathEqualTo("/api/group")).willReturn(aResponse().withStatus(404)))

            client.get().uri("/api/member/{id}", SPEC_MEMBER_ID).exchange().expectProblem(500, "INTERNAL_ERROR")
        }
    }

    @Nested
    inner class `추적과 접근 로그` {

        @Test
        fun `응답의 X-Trace-Id 와 같은 trace 를 group-api 호출에 traceparent 로 전달한다`() {
            stubSummary("""{"groups": []}""")

            val traceId = client.get().uri("/api/members?size=1").exchange()
                .expectStatus().isOk()
                .expectBody(String::class.java).returnResult()
                .responseHeaders.getFirst(TRACE_ID_HEADER)

            assertThat(traceId).matches("[0-9a-f]{32}")
            groupApi.verify(
                getRequestedFor(urlPathEqualTo("/api/groups/summary"))
                    // flags 는 sampled(01)에 OpenTelemetry 가 random trace ID 표시(02)를 더해 03 이 될 수 있다.
                    .withHeader("traceparent", matching("00-$traceId-[0-9a-f]{16}-[0-9a-f]{2}")),
            )
        }

        @Test
        fun `클라이언트가 보낸 traceparent 의 trace 를 이어받아 group-api 까지 전달한다`() {
            stubSummary("""{"groups": []}""")
            val traceId = newTraceId()

            client.get().uri("/api/members?size=1").header("traceparent", traceparent(traceId)).exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(TRACE_ID_HEADER, traceId)

            groupApi.verify(getRequestedFor(urlPathEqualTo("/api/groups/summary")).withHeader("traceparent", containing(traceId)))
        }

        @Test
        fun `재시도한 group-api 호출도 같은 trace 이고, 503 오류 응답에 traceId 가 있다`() {
            groupApi.stubFor(get(urlPathEqualTo("/api/group")).willReturn(aResponse().withStatus(500)))
            val traceId = newTraceId()

            client.get().uri("/api/member/{id}", SPEC_MEMBER_ID).header("traceparent", traceparent(traceId)).exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().valueEquals(TRACE_ID_HEADER, traceId)
                .expectBody().jsonPath("$.traceId").isEqualTo(traceId)

            groupApi.verify(2, getRequestedFor(urlPathEqualTo("/api/group")).withHeader("traceparent", containing(traceId)))
        }

        @Test
        fun `요청마다 trace ID 가 붙은 접근 로그를 JSON 로그 파일에 남긴다`() {
            val traceId = newTraceId()

            client.get().uri("/api/member/{id}", UNKNOWN).header("traceparent", traceparent(traceId)).exchange()
                .expectStatus().isNotFound()

            val line = awaitLogLine { traceId in it && "GET /api/member/$UNKNOWN 404" in it }
            assertThat(JsonPath.read<String>(line, "$.log.level")).isEqualTo("INFO")
            assertThat(JsonPath.read<String>(line, "$.traceId")).isEqualTo(traceId)
            assertThat(JsonPath.read<String>(line, "$.http.request.method")).isEqualTo("GET")
            assertThat(JsonPath.read<String>(line, "$.url.path")).isEqualTo("/api/member/$UNKNOWN")
            assertThat(JsonPath.read<Int>(line, "$.http.response.status_code")).isEqualTo(404)
            assertThat(JsonPath.read<Number>(line, "$.event.duration").toLong()).isPositive()
        }

        @Test
        fun `헬스체크 요청은 접근 로그를 남기지 않는다`() {
            val healthTrace = newTraceId()
            val apiTrace = newTraceId()

            client.get().uri("/actuator/health").header("traceparent", traceparent(healthTrace)).exchange().expectStatus().isOk()
            client.get().uri("/api/member/{id}", UNKNOWN).header("traceparent", traceparent(apiTrace)).exchange()
                .expectStatus().isNotFound()

            // 뒤에 보낸 /api 요청의 로그가 기록될 때까지 기다린 뒤, 앞선 헬스체크 로그가 없는지 본다.
            awaitLogLine { apiTrace in it }
            assertThat(Files.readAllLines(testLogFile)).noneMatch { healthTrace in it }
        }
    }

    @Nested
    inner class `운영 엔드포인트` {

        @Test
        fun `OpenAPI 문서가 커밋된 스냅샷 docs-openapi_yaml 과 같다`() {
            // 응답 Content-Type(application/vnd.oai.openapi)에 charset 이 없어 String 으로 받으면 ISO-8859-1 로 읽힌다.
            val actual = client.get().uri("/v3/api-docs.yaml").exchange()
                .expectStatus().isOk()
                .expectBody(ByteArray::class.java).returnResult().responseBody!!
                .toString(Charsets.UTF_8)

            verifyOpenApiSnapshot(actual)
        }

        @Test
        fun `health 는 group-api 상태와 무관하게 UP 이다`() {
            groupApi.stubFor(get(urlPathEqualTo("/api/groups/summary")).willReturn(aResponse().withStatus(503)))

            client.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP")
        }

        @Test
        fun `OpenAPI 문서에 두 API 가 있다`() {
            client.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.paths['/api/members'].get").exists()
                .jsonPath("$.paths['/api/member/{memberId}'].get").exists()
        }

        @Test
        fun `Swagger UI 를 제공한다`() {
            client.get().uri("/swagger-ui/index.html").exchange().expectStatus().isOk()
        }

        @Test
        fun `없는 경로는 404 NOT_FOUND`() {
            client.get().uri("/api/nothing").exchange().expectProblem(404, "NOT_FOUND")
        }

        @Test
        fun `JSON 이 아닌 응답 형식(YAML)을 요청하면 406 이고 group-api 를 호출하지 않는다`() {
            client.get().uri("/api/member/{id}", SPEC_MEMBER_ID).header("Accept", "application/yaml").exchange()
                .expectProblem(406, "INVALID_REQUEST")

            groupApi.verify(0, getRequestedFor(urlPathEqualTo("/api/group")))
        }
    }

    private data class Member(val id: String, val name: String)

    private fun stubSummary(body: String) {
        groupApi.stubFor(get(urlPathEqualTo("/api/groups/summary")).willReturn(okJson(body.trimIndent())))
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
