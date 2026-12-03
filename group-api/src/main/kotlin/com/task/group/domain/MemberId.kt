package com.task.group.domain

/**
 * 멤버 ID. 영소문자·숫자 10자리다.
 * group-api 는 멤버를 이 ID(논리 키)로만 알고, 멤버의 다른 정보는 갖지 않는다.
 */
@JvmInline
value class MemberId private constructor(val value: String) {

    override fun toString(): String = value

    companion object {
        private val PATTERN = Regex("^[a-z0-9]{10}$")

        fun of(raw: String): MemberId {
            if (!PATTERN.matches(raw)) throw InvalidMemberIdException(raw)
            return MemberId(raw)
        }
    }
}

class InvalidMemberIdException(val rawValue: String) :
    RuntimeException("Invalid member id: '$rawValue'. It must be 10 lowercase letters or digits.")
