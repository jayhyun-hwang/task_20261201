package com.task.group.application.query

import com.task.group.application.port.GroupReadPort
import com.task.group.domain.MemberId
import org.springframework.stereotype.Component

/** 멤버 ID 들이 소속된 그룹의 요약을 조회한다. 중복 ID 는 Set 으로 합쳐진다. */
data class GetGroupSummariesQuery(val memberIds: Set<MemberId>) : Query<List<GroupSummaryView>> {
    init {
        if (memberIds.isEmpty()) {
            throw InvalidQueryException("memberIds must contain at least one member id.")
        }
        if (memberIds.size > MAX_MEMBER_IDS) {
            throw InvalidQueryException("memberIds must not exceed $MAX_MEMBER_IDS distinct ids, but was ${memberIds.size}.")
        }
    }

    companion object {
        const val MAX_MEMBER_IDS = 100
    }
}

/** 소속 그룹이 없거나 존재하지 않는 멤버 ID 는 결과에서 빠진다. */
@Component
class GetGroupSummariesHandler(
    private val groupReadPort: GroupReadPort,
) : QueryHandler<GetGroupSummariesQuery, List<GroupSummaryView>> {

    override fun handle(query: GetGroupSummariesQuery): List<GroupSummaryView> =
        groupReadPort.findSummariesByMemberIds(query.memberIds)
}
