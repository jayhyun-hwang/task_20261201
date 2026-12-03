package com.task.group.application.port

import com.task.group.application.query.GroupSummaryView
import com.task.group.application.query.MemberGroupView
import com.task.group.domain.MemberId

/** 그룹 조회 모델을 읽는 포트. 저장소 구현은 infrastructure 에 있다. */
interface GroupReadPort {

    /** 멤버 ID 들이 소속된 그룹 요약을 그룹 이름 순으로 반환한다. */
    fun findSummariesByMemberIds(memberIds: Set<MemberId>): List<GroupSummaryView>

    /** 멤버의 소속 그룹 상세를 반환한다. 소속 그룹이 없으면 null 이다. */
    fun findMemberGroup(memberId: MemberId): MemberGroupView?
}
