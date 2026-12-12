package com.alkkuni.api.admin

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.LocalDateTime

/**
 * 관리자 감사 로그(V31 admin_audit_log). 변경하는 서비스의 트랜잭션 안에서 부른다. 기록이 실패하면 변경도 롤백된다.
 * INSERT만 있다. 수정·삭제 경로를 두지 않아 "추가만 한다"가 코드 구조로 지켜진다(엔티티를 두지 않는 이유).
 */
@Component
class AdminAuditLogger(
    private val jdbc: JdbcTemplate,
    private val jsonMapper: JsonMapper,
    private val clock: Clock,
) {
    fun record(adminId: Long, action: String, recallId: Long, before: Map<String, Any?>, after: Map<String, Any?>) {
        jdbc.update(
            """
            INSERT INTO admin_audit_log (member_id, action, target_type, target_id, before, after, created_at)
            VALUES (?, ?, 'RECALL', ?, ?::jsonb, ?::jsonb, ?)
            """.trimIndent(),
            adminId, action, recallId, json(before), json(after), LocalDateTime.now(clock),
        )
    }

    // 시각은 문자열(ISO)로 남긴다. 숫자 배열로 직렬화되면 SQL로 읽기 어렵다
    private fun json(values: Map<String, Any?>): String =
        jsonMapper.writeValueAsString(values.mapValues { (_, v) -> if (v is LocalDateTime) v.toString() else v })
}
