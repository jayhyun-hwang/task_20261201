package com.task.member.infrastructure.config

import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.servers.Server
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class OpenApiConfig {

    @Bean
    fun openApi(): OpenAPI = OpenAPI()
        .info(
            Info()
                .title("Member API")
                .version("v1")
                .description(
                    """
                    멤버 조회 서비스. 사용자가 호출하는 외부 공개 API 다.
                    멤버 기본 정보는 member-db 에서, 그룹 정보는 group-api 를 호출해 얻는다.
                    - 시각은 모두 UTC 이며 `yyyy-MM-dd HH:mm` 형식이다.
                    - 오류는 RFC 9457 ProblemDetail 형식이며 `code` 필드로 원인을 구분한다.
                    - 모든 응답에 `X-Trace-Id` 헤더로 trace ID 를 내려준다. 오류 응답에는 같은 값이 `traceId` 필드로도 들어간다.
                    - 요청에 W3C `traceparent` 헤더가 있으면 그 trace 를 이어받는다.
                    """.trimIndent(),
                ),
        )
        // 상대 경로로 두면 어느 주소·포트로 띄워도 Swagger UI 에서 바로 호출할 수 있고,
        // 문서(docs/openapi.yaml)도 실행 환경과 무관하게 같아진다.
        .servers(listOf(Server().url("/").description("이 문서를 제공하는 서버")))
}
