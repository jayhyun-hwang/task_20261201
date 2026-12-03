package com.task.member.infrastructure.config

import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class OpenApiConfig {

    @Bean
    fun openApi(): OpenAPI = OpenAPI().info(
        Info()
            .title("Member API")
            .version("v1")
            .description(
                """
                멤버 조회 서비스. 사용자가 호출하는 외부 공개 API 다.
                멤버 기본 정보는 member-db 에서, 그룹 정보는 group-api 를 호출해 얻는다.
                - 시각은 모두 UTC 이며 `yyyy-MM-dd HH:mm` 형식이다.
                - 오류는 RFC 9457 ProblemDetail 형식이며 `code` 필드로 원인을 구분한다.
                """.trimIndent(),
            ),
    )
}
