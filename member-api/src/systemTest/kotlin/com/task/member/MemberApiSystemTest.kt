package com.task.member

import com.jayway.jsonpath.JsonPath
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/**
 * 풀스택 e2e. 실제로 떠 있는 member-api → group-api → member-db·group-db 를 HTTP 로만 검증한다. (블랙박스)
 * scripts/test-all.sh 가 전체 스택을 띄운 뒤 SYSTEM_TEST_BASE_URL 을 주고 실행한다.
 */
@EnabledIfEnvironmentVariable(named = "SYSTEM_TEST_BASE_URL", matches = ".+")
class MemberApiSystemTest {

    private val client = RestTestClient.bindToServer().baseUrl(System.getenv("SYSTEM_TEST_BASE_URL")).build()

    @Test
    fun `명세 예시 멤버의 상세는 group-api 가 준 그룹 정보를 포함한다`() {
        client.get().uri("/api/member/tu3fgxd45k").exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.id").isEqualTo("tu3fgxd45k")
            .jsonPath("$.registeredDate").isEqualTo("2026-08-15 13:00")
            .jsonPath("$.group.id").isEqualTo("arutjf9348")
            .jsonPath("$.group.name").isEqualTo("Test1")
            .jsonPath("$.group.registeredDate").isEqualTo("2026-08-15 13:00")
            .jsonPath("$.group.pricing").isEqualTo("Premium")
            .jsonPath("$.group.permission").isEqualTo("Editor")
    }

    @Test
    fun `전체 100명 중 95명은 그룹 이름·권한이 있고 5명은 미소속이다`() {
        val json = client.get().uri("/api/members?size=100").exchange()
            .expectStatus().isOk()
            .expectBody(String::class.java).returnResult().responseBody!!

        val groups = JsonPath.read<List<String?>>(json, "$.members[*].group")
        val permissions = JsonPath.read<List<String?>>(json, "$.members[*].permission")

        assertThat(groups).hasSize(100)
        assertThat(groups.count { it == null }).isEqualTo(5)
        assertThat(groups.filterNotNull().toSet()).isEqualTo((1..10).map { "Test$it" }.toSet())
        assertThat(permissions.filterNotNull()).hasSize(95).allMatch { it in setOf("Viewer", "Editor", "Admin") }
    }

    @Test
    fun `여러 페이지를 넘겨도 같은 멤버가 두 번 나오지 않는다`() {
        val ids = (0 until 5).flatMap { page ->
            val json = client.get().uri("/api/members?page={p}&size=20&sort=name,desc", page).exchange()
                .expectStatus().isOk()
                .expectBody(String::class.java).returnResult().responseBody!!
            JsonPath.read<List<String>>(json, "$.members[*].id")
        }

        assertThat(ids).hasSize(100).doesNotHaveDuplicates()
    }

    @Test
    fun `그룹 미소속 멤버의 상세는 group 이 null 이다`() {
        client.get().uri("/api/member/9gy1pjx5aa").exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.id").isEqualTo("9gy1pjx5aa")
            .jsonPath("$.group").isEmpty()
    }

    /**
     * scripts/test-all.sh 가 두 서비스의 로그 파일 위치를 넘겨줄 때만 실행한다.
     * (member-api 로그는 작업 디렉터리에, group-api 로그는 읽기 전용으로 마운트된다)
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "GROUP_API_LOG_FILE", matches = ".+")
    fun `trace ID 하나로 member-api 와 group-api 의 로그를 이어 볼 수 있다`() {
        val traceId = UUID.randomUUID().toString().replace("-", "")
        val traceparent = "00-$traceId-${UUID.randomUUID().toString().replace("-", "").take(16)}-01"

        client.get().uri("/api/member/tu3fgxd45k").header("traceparent", traceparent).exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-Trace-Id", traceId)

        val memberLine = awaitLogLine(System.getenv("MEMBER_API_LOG_FILE"), traceId, "GET /api/member/tu3fgxd45k 200")
        val groupLine = awaitLogLine(System.getenv("GROUP_API_LOG_FILE"), traceId, "GET /api/group?memberId=tu3fgxd45k 200")

        assertThat(JsonPath.read<String>(memberLine, "$.service.name")).isEqualTo("member-api")
        assertThat(JsonPath.read<String>(groupLine, "$.service.name")).isEqualTo("group-api")
        assertThat(JsonPath.read<String>(groupLine, "$.traceId")).isEqualTo(JsonPath.read<String>(memberLine, "$.traceId"))
    }

    /** 접근 로그는 응답 뒤에 기록될 수 있어 잠시 기다린다. */
    private fun awaitLogLine(file: String, vararg fragments: String): String {
        val path = Path.of(file)
        val deadline = System.currentTimeMillis() + 5_000
        while (true) {
            if (Files.exists(path)) {
                Files.readAllLines(path).lastOrNull { line -> fragments.all { it in line } }?.let { return it }
            }
            check(System.currentTimeMillis() < deadline) { "$file 에서 ${fragments.toList()} 를 포함한 로그 줄을 찾지 못했습니다." }
            Thread.sleep(50)
        }
    }

    @Test
    fun `없는 멤버는 404 MEMBER_NOT_FOUND`() {
        client.get().uri("/api/member/zzzzzzzzz0").exchange()
            .expectStatus().isNotFound()
            .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
            .expectBody().jsonPath("$.code").isEqualTo("MEMBER_NOT_FOUND")
    }
}
