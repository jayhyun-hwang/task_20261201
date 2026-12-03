package com.task.member

/** infra/db/seed 더미 데이터 중 e2e 테스트가 기대값으로 쓰는 값. */
object SeedData {
    const val TOTAL_MEMBERS = 100

    /** 명세 예시 멤버 (가입 2026-08-15 13:00 UTC) */
    const val SPEC_MEMBER_ID = "tu3fgxd45k"
    const val SPEC_MEMBER_NAME = "Ryan Lim"
    const val SPEC_MEMBER_EMAIL = "ryan.lim@company.com"
    const val SPEC_MEMBER_ADDRESS = "seoul, gangnamgu"

    /** 이름 오름차순 처음 3명 */
    val FIRST_THREE_ASC = listOf("wtw1udcqw1", "pzg7xly2fc", "cv4np8h4re")

    /** 이름 내림차순 첫 번째 (Zoe Park) */
    const val FIRST_DESC = "tvl6hko02q"

    /** 동명이인 Hannah Kim 두 명 (ID 오름차순) */
    val SAME_NAME_IDS = listOf("fnz7juh5a6", "ugqd53wmt9")

    /** 형식은 맞지만 없는 ID */
    const val UNKNOWN = "zzzzzzzzz0"
}
