package com.alkkuni.core.recall.repository

import com.alkkuni.core.recall.entity.Recall
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query

interface RecallRepository : JpaRepository<Recall, Long> {
    // 제품 상세의 회수 이력. 매칭(RecallMatcher)이 연결한 회수만 읽는다. 연결은 건강기능식품 회수만 하므로 유형은 다시 보지 않는다.
    fun findAllByProductIdOrderById(productId: Long): List<Recall>

    // 매칭할 회수: 건강기능식품 중 아직 매칭 전이거나 검수 대기·후보 없음인 것. 연결된 건(자동·확정)은 다시 보지 않는다.
    // 목록에서 빠진(DELISTED) 회수도 상세 이력에 나오므로 맞춘다.
    // 잠근다: 매칭 트랜잭션(수 초) 동안 관리자 검수가 같은 회수를 바꾸면, 매칭이 읽어 둔 옛 값을 저장해 확정 연결을 지운다.
    // 관리자가 먼저 잠갔으면 여기서 기다렸다가 바뀐 상태로 조건을 다시 보고(CONFIRMED면 빠진다) 진행한다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
        SELECT r FROM Recall r
        WHERE r.productType = :productType
          AND (r.matchStatus IS NULL
               OR r.matchStatus IN (com.alkkuni.core.recall.enums.RecallMatchStatus.PENDING_REVIEW,
                                    com.alkkuni.core.recall.enums.RecallMatchStatus.NO_MATCH))
        ORDER BY r.id
        """,
    )
    fun findMatchTargets(productType: String): List<Recall>

    // 관리자 검수(수락·거절·해제)가 회수 행을 잠근다. 새벽 매칭 batch와 겹쳐도 한쪽이 끝난 뒤 최신 상태로 판단한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Recall r WHERE r.id = :id")
    fun findByIdForUpdate(id: Long): Recall?

    // 소식 목록. DELISTED도 회수 사실은 그대로라 남긴다. 등록일이 없는 행(배포 전에 이미 빠진 건)은 뒤로 보낸다.
    // ponytail: 건강기능식품 회수가 수십 건이라 인덱스 없이 정렬한다. 수천 건이 되면 (product_type, registered_at) 인덱스
    @Query("SELECT r FROM Recall r WHERE r.productType = :productType ORDER BY r.registeredAt DESC NULLS LAST, r.id DESC")
    fun findNews(productType: String, pageable: Pageable): Page<Recall>
}
