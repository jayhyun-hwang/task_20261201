package com.task.member.application.query

/** CQRS 의 조회 요청. [R] 은 조회 결과 타입이다. */
interface Query<R>

/** Query 하나를 처리한다. 조회만 하고 상태를 바꾸지 않는다. */
fun interface QueryHandler<Q : Query<R>, R> {
    fun handle(query: Q): R
}

/** Query 의 입력값이 규칙에 맞지 않는다. */
class InvalidQueryException(message: String) : RuntimeException(message)
