package com.task.group.infrastructure.persistence

import com.task.group.application.port.GroupReadPort
import com.task.group.application.query.GroupMemberView
import com.task.group.application.query.GroupSummaryView
import com.task.group.application.query.MemberGroupView
import com.task.group.domain.MemberId
import com.task.group.domain.Permission
import com.task.group.domain.Pricing
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.OffsetDateTime

/** 조회 모델 전용 SQL 로 [GroupReadPort] 를 구현한다. (CQRS 조회 측: 엔티티 없이 View 를 바로 만든다.) */
@Repository
class JdbcGroupReadAdapter(
    private val jdbcClient: JdbcClient,
) : GroupReadPort {

    override fun findSummariesByMemberIds(memberIds: Set<MemberId>): List<GroupSummaryView> {
        val rows = jdbcClient.sql(SUMMARY_SQL)
            .param("memberIds", memberIds.map { it.value })
            .query { rs, _ ->
                SummaryRow(
                    groupId = rs.getString("group_id"),
                    groupName = rs.getString("group_name"),
                    totalMemberCount = rs.getInt("total_member_count"),
                    memberId = rs.getString("member_id"),
                    permission = rs.getString("permission"),
                )
            }
            .list()

        // 그룹 이름 순서를 유지하며 그룹별로 묶는다.
        return rows.groupBy { it.groupId }.values.map { groupRows ->
            val first = groupRows.first()
            GroupSummaryView(
                groupId = first.groupId,
                groupName = first.groupName,
                totalMemberCount = first.totalMemberCount,
                members = groupRows.map { GroupMemberView(MemberId.of(it.memberId), Permission.valueOf(it.permission)) },
            )
        }
    }

    override fun findMemberGroup(memberId: MemberId): MemberGroupView? =
        jdbcClient.sql(MEMBER_GROUP_SQL)
            .param("memberId", memberId.value)
            .query { rs, _ ->
                MemberGroupView(
                    memberId = MemberId.of(rs.getString("member_id")),
                    groupId = rs.getString("group_id"),
                    groupName = rs.getString("group_name"),
                    registeredAt = rs.getObject("registered_at", OffsetDateTime::class.java).toInstant(),
                    pricing = Pricing.valueOf(rs.getString("pricing")),
                    permission = Permission.valueOf(rs.getString("permission")),
                )
            }
            .optional()
            .orElse(null)

    private data class SummaryRow(
        val groupId: String,
        val groupName: String,
        val totalMemberCount: Int,
        val memberId: String,
        val permission: String,
    )

    private companion object {
        // 요청 멤버의 소속(target)과, 그 그룹들의 전체 인원(counts)을 함께 조회한다.
        val SUMMARY_SQL = """
            WITH target AS (
                SELECT member_id, group_id, permission
                FROM group_members
                WHERE member_id IN (:memberIds)
            ), counts AS (
                SELECT group_id, COUNT(*) AS total
                FROM group_members
                WHERE group_id IN (SELECT group_id FROM target)
                GROUP BY group_id
            )
            SELECT g.id AS group_id, g.name AS group_name, c.total AS total_member_count,
                   t.member_id, t.permission
            FROM target t
            JOIN groups g ON g.id = t.group_id
            JOIN counts c ON c.group_id = t.group_id
            ORDER BY g.name, g.id, t.member_id
        """.trimIndent()

        val MEMBER_GROUP_SQL = """
            SELECT gm.member_id, g.id AS group_id, g.name AS group_name,
                   gm.registered_at, g.pricing, gm.permission
            FROM group_members gm
            JOIN groups g ON g.id = gm.group_id
            WHERE gm.member_id = :memberId
        """.trimIndent()
    }
}
