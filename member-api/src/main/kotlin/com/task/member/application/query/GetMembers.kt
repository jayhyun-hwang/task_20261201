package com.task.member.application.query

import com.task.member.application.port.GroupQueryPort
import com.task.member.application.port.MemberReadPort
import com.task.member.application.port.SortDirection
import org.springframework.stereotype.Component

/** 멤버 목록을 이름 순으로 페이징 조회한다. [page] 는 0부터 시작한다. */
data class GetMembersQuery(
    val page: Int,
    val size: Int,
    val direction: SortDirection,
) : Query<MemberPageView> {
    init {
        if (page < 0) throw InvalidQueryException("page must be 0 or greater, but was $page.")
        if (size !in 1..MAX_SIZE) throw InvalidQueryException("size must be between 1 and $MAX_SIZE, but was $size.")
    }

    val offset: Long get() = page.toLong() * size

    companion object {
        const val DEFAULT_SIZE = 20
        const val MAX_SIZE = 100
    }
}

/**
 * 1. member-db 에서 이름 순으로 한 페이지를 읽는다.
 * 2. 그 페이지의 멤버 ID 로 group-api 를 한 번만 호출해(N+1 없음) 그룹 이름·권한을 붙인다.
 */
@Component
class GetMembersHandler(
    private val memberReadPort: MemberReadPort,
    private val groupQueryPort: GroupQueryPort,
) : QueryHandler<GetMembersQuery, MemberPageView> {

    override fun handle(query: GetMembersQuery): MemberPageView {
        val total = memberReadPort.count()
        val items = memberReadPort.findPage(query.offset, query.size, query.direction)
        val memberships = if (items.isEmpty()) emptyMap() else groupQueryPort.findMemberships(items.map { it.id })

        return MemberPageView(
            members = items.map { item ->
                val membership = memberships[item.id]
                MemberSummaryView(
                    id = item.id,
                    name = item.name,
                    groupName = membership?.groupName,
                    permission = membership?.permission,
                )
            },
            page = query.page,
            size = query.size,
            totalElements = total,
        )
    }
}
