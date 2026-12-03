package com.task.group.api

import io.micrometer.tracing.Tracer
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.slf4j.event.Level
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

/** 응답마다 내려주는 trace ID 헤더. 사용자가 오류를 알릴 때 이 값으로 member-api·group-api 의 로그를 찾는다. */
const val TRACE_ID_HEADER = "X-Trace-Id"

/** 현재 요청의 trace ID. tracing 이 구성되지 않은 환경(예: @WebMvcTest)에서는 null 이다. */
fun ObjectProvider<Tracer>.currentTraceId(): String? = getIfAvailable()?.currentSpan()?.context()?.traceId()

/**
 * 모든 응답에 [TRACE_ID_HEADER] 를 붙이고, `/api` 요청은 끝날 때 접근 로그를 한 줄 남긴다.
 *
 * - trace ID 는 Micrometer Tracing 이 MDC 에 넣으므로 이 로그를 포함한 모든 JSON 로그 줄에 함께 기록된다.
 * - 요청에 W3C `traceparent` 헤더가 있으면(member-api 가 보낸다) 그 trace 를 이어받는다.
 * - 관측 필터(ServerHttpObservationFilter) 안쪽에서 실행되어야 현재 span 을 볼 수 있다. 기본 필터 순서가 그렇다.
 * - `/actuator`(헬스체크)·Swagger 요청은 접근 로그를 남기지 않는다.
 */
@Component
class AccessLogFilter(
    private val tracer: ObjectProvider<Tracer>,
) : OncePerRequestFilter() {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        tracer.currentTraceId()?.let { response.setHeader(TRACE_ID_HEADER, it) }
        if (!request.requestURI.startsWith("/api/")) {
            chain.doFilter(request, response)
            return
        }

        val startedAt = System.nanoTime()
        var status: Int? = null
        try {
            chain.doFilter(request, response)
            status = response.status
        } finally {
            // 예외가 필터 밖으로 나가면 컨테이너가 500 으로 응답한다.
            logAccess(request, status ?: HttpServletResponse.SC_INTERNAL_SERVER_ERROR, System.nanoTime() - startedAt)
        }
    }

    private fun logAccess(request: HttpServletRequest, status: Int, elapsedNanos: Long) {
        val query = request.queryString
        val target = if (query == null) request.requestURI else "${request.requestURI}?$query"
        val event = log.atLevel(if (status >= 500) Level.WARN else Level.INFO)
            // ECS 필드 이름을 따른다. event.duration 은 나노초다.
            .addKeyValue("http.request.method", request.method)
            .addKeyValue("url.path", request.requestURI)
            .addKeyValue("http.response.status_code", status)
            .addKeyValue("event.duration", elapsedNanos)
        if (query != null) event.addKeyValue("url.query", query)
        event.log("{} {} {} {}ms", request.method, target, status, elapsedNanos / 1_000_000)
    }
}
