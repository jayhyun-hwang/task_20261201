package com.task.group.domain

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class MemberIdTest {

    @Test
    fun `영소문자와 숫자 10자리면 생성된다`() {
        assertThat(MemberId.of("tu3fgxd45k").value).isEqualTo("tu3fgxd45k")
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "short", "tu3fgxd45k1", "TU3FGXD45K", "tu3fgxd45-", "tu3fg d45k", "멤버아이디입니다다다"])
    fun `형식이 다르면 InvalidMemberIdException 이 발생한다`(raw: String) {
        assertThatThrownBy { MemberId.of(raw) }
            .isInstanceOf(InvalidMemberIdException::class.java)
            .hasMessageContaining(raw)
    }
}
