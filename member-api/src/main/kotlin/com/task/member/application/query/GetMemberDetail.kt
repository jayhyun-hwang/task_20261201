package com.task.member.application.query

import com.task.member.application.port.GroupQueryPort
import com.task.member.application.port.MemberReadPort
import com.task.member.domain.MemberId
import org.springframework.stereotype.Component

/** 멤버 기본 정보와 소속 그룹 상세를 조회한다. */
data class GetMemberDetailQuery(val memberId: MemberId) : Query<MemberDetailView>

/**
 * 1. member-db 에서 멤버 기본 정보를 읽는다. 없으면 group-api 를 호출하지 않고 끝낸다.
 * 2. group-api 에서 소속 그룹 상세를 받아 붙인다. 미소속이면 group 은 null 이다.
 */
@Component
class GetMemberDetailHandler(
    private val memberReadPort: MemberReadPort,
    private val groupQueryPort: GroupQueryPort,
) : QueryHandler<GetMemberDetailQuery, MemberDetailView> {

    override fun handle(query: GetMemberDetailQuery): MemberDetailView {
        val profile = memberReadPort.findById(query.memberId) ?: throw MemberNotFoundException(query.memberId)
        val group = groupQueryPort.findGroupOf(query.memberId)

        return MemberDetailView(
            id = profile.id,
            name = profile.name,
            email = profile.email,
            address = profile.address,
            registeredAt = profile.registeredAt,
            group = group?.let {
                MemberGroupView(
                    id = it.groupId,
                    name = it.groupName,
                    registeredAt = it.registeredAt,
                    pricing = it.pricing,
                    permission = it.permission,
                )
            },
        )
    }
}

class MemberNotFoundException(val memberId: MemberId) : RuntimeException("Member not found: $memberId")
