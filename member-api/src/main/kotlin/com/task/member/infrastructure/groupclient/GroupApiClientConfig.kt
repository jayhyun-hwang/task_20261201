package com.task.member.infrastructure.groupclient

import org.springframework.context.annotation.Configuration
import org.springframework.resilience.annotation.EnableResilientMethods
import org.springframework.web.service.registry.ImportHttpServices

/**
 * group-api 클라이언트를 HTTP Service 그룹 "group-api" 로 등록한다.
 * base-url·타임아웃은 `spring.http.serviceclient.group-api.*` 설정으로 정한다. (application.yml)
 * `@EnableResilientMethods` 는 [GroupQueryAdapter] 의 `@Retryable` 을 켠다.
 */
@Configuration
@EnableResilientMethods
@ImportHttpServices(group = "group-api", types = [GroupApiClient::class])
class GroupApiClientConfig
