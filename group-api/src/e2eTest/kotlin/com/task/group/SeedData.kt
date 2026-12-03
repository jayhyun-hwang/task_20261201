package com.task.group

/** infra/db/seed 더미 데이터 중 e2e 테스트가 기대값으로 쓰는 값. */
object SeedData {
    /** 명세 예시 멤버: Test1 그룹 Editor, 2026-08-15 13:00 추가 */
    const val SPEC_MEMBER_1 = "tu3fgxd45k"

    /** 명세 예시 멤버: Test1 그룹 Viewer */
    const val SPEC_MEMBER_2 = "dj8fy4bewk"

    const val GROUP_1_ID = "arutjf9348"
    const val GROUP_1_NAME = "Test1"
    const val GROUP_1_SIZE = 15

    /** Test2(Free, 13명)의 Admin 멤버 */
    const val GROUP_2_ADMIN = "uca74fv6mh"
    const val GROUP_2_ID = "kpavihwguc"
    const val GROUP_2_NAME = "Test2"
    const val GROUP_2_SIZE = 13

    /** 그룹에 소속되지 않은 멤버 5명 */
    val UNGROUPED = listOf("9gy1pjx5aa", "oss9jlmxth", "q3g426xsip", "rmh7vbpe9w", "ws8sbce2iz")

    /** 형식은 맞지만 어디에도 없는 ID */
    const val UNKNOWN = "zzzzzzzzz0"
}
