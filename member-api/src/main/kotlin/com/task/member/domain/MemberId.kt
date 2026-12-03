package com.task.member.domain

/** 멤버 ID. 영소문자·숫자 10자리다. */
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
