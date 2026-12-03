package com.task.member

import org.assertj.core.api.Assertions.assertThat
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/** W3C trace context 의 trace ID (16바이트, 소문자 hex 32자). 테스트마다 새로 만들어 로그에서 그 요청만 찾는다. */
fun newTraceId(): String = UUID.randomUUID().toString().replace("-", "")

/** 클라이언트가 보내는 W3C `traceparent` 헤더 값. (version-traceId-parentSpanId-flags) */
fun traceparent(traceId: String): String = "00-$traceId-${newTraceId().take(16)}-01"

/** 테스트 중 앱이 쓰는 JSON 로그 파일. LOG_DIR 은 Gradle 이 build/logs 로 넘긴다. */
val testLogFile: Path = Path.of(System.getProperty("LOG_DIR"), "member-api.json")

/**
 * JSON 로그 파일에서 [predicate] 에 맞는 마지막 줄을 기다려 돌려준다.
 * 접근 로그는 응답을 보낸 뒤에 기록될 수 있으므로 바로 읽지 않고 잠시 기다린다.
 */
fun awaitLogLine(file: Path = testLogFile, timeoutMillis: Long = 5_000, predicate: (String) -> Boolean): String {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (true) {
        if (Files.exists(file)) {
            Files.readAllLines(file).lastOrNull(predicate)?.let { return it }
        }
        check(System.currentTimeMillis() < deadline) { "$file 에서 기대한 로그 줄을 ${timeoutMillis}ms 안에 찾지 못했습니다." }
        Thread.sleep(50)
    }
}

/**
 * 실행 중인 앱의 OpenAPI 문서가 커밋된 스냅샷(docs/openapi.yaml)과 같은지 확인한다.
 * `-PupdateOpenApi` 로 실행하면 비교하지 않고 스냅샷을 갱신한다. (build.gradle.kts 참고)
 */
fun verifyOpenApiSnapshot(actual: String) {
    val snapshot = Path.of(System.getProperty("openapi.snapshot"))
    if (System.getProperty("openapi.update").toBoolean()) {
        Files.createDirectories(snapshot.parent)
        Files.writeString(snapshot, actual)
        return
    }
    val hint = "의도한 API 변경이면 infra/test.sh e2eTest -PupdateOpenApi 로 스냅샷을 갱신하세요."
    assertThat(snapshot).withFailMessage("%s 가 없습니다. %s", snapshot, hint).exists()
    assertThat(actual).withFailMessage("OpenAPI 문서가 %s 와 다릅니다. %s", snapshot, hint).isEqualTo(Files.readString(snapshot))
}
