package com.task.member.infrastructure.persistence

import com.task.member.application.port.MemberListItem
import com.task.member.application.port.MemberProfile
import com.task.member.application.port.MemberReadPort
import com.task.member.application.port.SortDirection
import com.task.member.domain.MemberId
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.OffsetDateTime

/** 조회 모델 전용 SQL 로 [MemberReadPort] 를 구현한다. (CQRS 조회 측: 필요한 컬럼만 읽어 바로 모델을 만든다.) */
@Repository
class JdbcMemberReadAdapter(
    private val jdbcClient: JdbcClient,
) : MemberReadPort {

    override fun findPage(offset: Long, limit: Int, direction: SortDirection): List<MemberListItem> {
        // 정렬 방향은 사용자 입력 문자열이 아니라 enum 에서만 만든다.
        val order = when (direction) {
            SortDirection.ASC -> "ORDER BY name ASC, id ASC"
            SortDirection.DESC -> "ORDER BY name DESC, id DESC"
        }
        return jdbcClient.sql("SELECT id, name FROM members $order LIMIT :limit OFFSET :offset")
            .param("limit", limit)
            .param("offset", offset)
            .query { rs, _ -> MemberListItem(MemberId.of(rs.getString("id")), rs.getString("name")) }
            .list()
    }

    override fun count(): Long =
        jdbcClient.sql("SELECT COUNT(*) FROM members").query(Long::class.java).single()

    override fun findById(id: MemberId): MemberProfile? =
        jdbcClient.sql("SELECT id, name, email, address, registered_at FROM members WHERE id = :id")
            .param("id", id.value)
            .query { rs, _ ->
                MemberProfile(
                    id = MemberId.of(rs.getString("id")),
                    name = rs.getString("name"),
                    email = rs.getString("email"),
                    address = rs.getString("address"),
                    registeredAt = rs.getObject("registered_at", OffsetDateTime::class.java).toInstant(),
                )
            }
            .optional()
            .orElse(null)
}
