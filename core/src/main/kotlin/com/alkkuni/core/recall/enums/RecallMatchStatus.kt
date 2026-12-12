package com.alkkuni.core.recall.enums

/**
 * 회수를 제품에 연결한 상태(PLANNING.md "회수 매칭·알림"). 건강기능식품이 아닌 회수와 아직 매칭 전인 회수는 null이다.
 * - AUTO_MATCHED: 신고번호가 같은 제품에 자동 연결
 * - PENDING_REVIEW: 이름이 비슷한 후보가 있어 사람의 확인을 기다림. 이름으로는 자동 연결하지 않는다
 * - NO_MATCH: 후보도 없음. 매일 다시 맞춘다(그사이 제품이 적재될 수 있다)
 * - CONFIRMED: 관리자가 후보를 수락(PR ④). 연결을 해제하면 남은 후보에 따라 PENDING_REVIEW·NO_MATCH로 돌아간다
 */
enum class RecallMatchStatus {
    AUTO_MATCHED,
    PENDING_REVIEW,
    NO_MATCH,
    CONFIRMED,
}
