package com.task.group.infrastructure.config

import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class OpenApiConfig {

    @Bean
    fun openApi(): OpenAPI = OpenAPI().info(
        Info()
            .title("Group API (internal)")
            .version("v1")
            .description(
                """
                그룹 조회 서비스. 사용자에게 직접 노출하지 않는 internal service 로, member-api 가 호출한다.
                - 시각은 모두 UTC 이며 `yyyy-MM-dd HH:mm` 형식이다.
                - 오류는 RFC 9457 ProblemDetail 형식이며 `code` 필드로 원인을 구분한다.
                """.trimIndent(),
            ),
    )
}
