package com.task.group.domain

/** 그룹 안에서 멤버가 가진 권한. [displayName] 은 API 응답에 쓰는 표기다. */
enum class Permission(val displayName: String) {
    VIEWER("Viewer"),
    EDITOR("Editor"),
    ADMIN("Admin"),
}
