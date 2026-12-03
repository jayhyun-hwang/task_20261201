package com.task.member.api

import com.task.member.application.port.GroupServiceUnavailableException
import com.task.member.application.query.InvalidQueryException
import com.task.member.application.query.MemberNotFoundException
import com.task.member.domain.InvalidMemberIdException
import io.micrometer.tracing.Tracer
import jakarta.servlet.http.HttpServletRequest
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.ServletWebRequest
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import java.net.URI

/** API 오류 식별 코드. ProblemDetail 의 `code` 필드로 내려간다. */
enum class ErrorCode(val status: HttpStatus) {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST),
    INVALID_MEMBER_ID(HttpStatus.BAD_REQUEST),
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
    GROUP_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),
    ;

    companion object {
        /** Spring MVC 표준 예외(파라미터 타입 불일치·없는 경로 등)의 상태 코드를 오류 코드로 바꾼다. */
        fun fromStatus(status: HttpStatusCode): ErrorCode = when {
            status.value() == 404 -> NOT_FOUND
            status.value() == 405 -> METHOD_NOT_ALLOWED
            status.is4xxClientError -> INVALID_REQUEST
            else -> INTERNAL_ERROR
        }
    }
}

/**
 * 모든 오류를 RFC 9457 ProblemDetail + `code` 형식으로 통일한다.
 * `traceId` 필드에는 응답 헤더 X-Trace-Id 와 같은 값을 넣어, 오류를 로그에서 바로 찾을 수 있게 한다.
 * group-api 의 계약 위반(GroupServiceContractException)과 그 밖의 예외는 내부 정보를 숨기고 500 으로 응답한다.
 */
@RestControllerAdvice
class ApiExceptionHandler(
    private val tracer: ObjectProvider<Tracer>,
) : ResponseEntityExceptionHandler() {

    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(InvalidMemberIdException::class)
    fun handleInvalidMemberId(e: InvalidMemberIdException, request: HttpServletRequest) =
        problem(ErrorCode.INVALID_MEMBER_ID, e.message, request)

    @ExceptionHandler(InvalidQueryException::class)
    fun handleInvalidQuery(e: InvalidQueryException, request: HttpServletRequest) =
        problem(ErrorCode.INVALID_REQUEST, e.message, request)

    @ExceptionHandler(MemberNotFoundException::class)
    fun handleMemberNotFound(e: MemberNotFoundException, request: HttpServletRequest) =
        problem(ErrorCode.MEMBER_NOT_FOUND, e.message, request)

    @ExceptionHandler(GroupServiceUnavailableException::class)
    fun handleGroupServiceUnavailable(e: GroupServiceUnavailableException, request: HttpServletRequest) =
        problem(ErrorCode.GROUP_SERVICE_UNAVAILABLE, "Group service is temporarily unavailable. Please retry later.", request)

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(e: Exception, request: HttpServletRequest): ResponseEntity<ProblemDetail> {
        log.error("Unexpected error on {} {}", request.method, request.requestURI, e)
        return problem(ErrorCode.INTERNAL_ERROR, "Unexpected error occurred.", request)
    }

    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val response = super.handleExceptionInternal(ex, body, headers, statusCode, request)
        (response?.body as? ProblemDetail)?.let { problem ->
            problem.setProperty("code", ErrorCode.fromStatus(statusCode).name)
            tracer.currentTraceId()?.let { problem.setProperty("traceId", it) }
            if (problem.instance == null && request is ServletWebRequest) {
                problem.instance = URI.create(request.request.requestURI)
            }
        }
        return response
    }

    private fun problem(code: ErrorCode, detail: String?, request: HttpServletRequest): ResponseEntity<ProblemDetail> {
        val problem = ProblemDetail.forStatusAndDetail(code.status, detail ?: code.status.reasonPhrase).apply {
            instance = URI.create(request.requestURI)
            setProperty("code", code.name)
            tracer.currentTraceId()?.let { setProperty("traceId", it) }
        }
        return ResponseEntity.status(code.status).body(problem)
    }
}
