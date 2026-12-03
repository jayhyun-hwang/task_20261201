package com.task.group.application.query

import com.task.group.application.port.GroupReadPort
import com.task.group.domain.MemberId
import org.springframework.stereotype.Component

/** 특정 멤버가 소속된 그룹의 상세를 조회한다. */
data class GetMemberGroupQuery(val memberId: MemberId) : Query<MemberGroupView>

@Component
class GetMemberGroupHandler(
    private val groupReadPort: GroupReadPort,
) : QueryHandler<GetMemberGroupQuery, MemberGroupView> {

    override fun handle(query: GetMemberGroupQuery): MemberGroupView =
        groupReadPort.findMemberGroup(query.memberId) ?: throw MemberGroupNotFoundException(query.memberId)
}

/** 멤버가 어느 그룹에도 소속되어 있지 않다. (group-api 는 멤버의 존재 여부는 알지 못한다.) */
class MemberGroupNotFoundException(val memberId: MemberId) :
    RuntimeException("Member '$memberId' does not belong to any group.")
