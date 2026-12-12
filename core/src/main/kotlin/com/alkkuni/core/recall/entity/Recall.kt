package com.alkkuni.core.recall.entity

import com.alkkuni.core.recall.enums.RecallListStatus
import com.alkkuni.core.recall.enums.RecallMatchStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.DynamicUpdate
import java.time.LocalDateTime

// 바뀐 칼럼만 UPDATE한다. 04:30 수집은 회수를 잠그지 않고 읽어 매일 seen()으로 고치는데, 모든 칼럼을 쓰면
// 그사이 관리자가 확정·해제한 product_id·match_status·matched_at을 옛 값으로 되돌린다(PR #95 리뷰). 수집은 매칭 칼럼을 바꾸지 않는다
@Entity
@DynamicUpdate
@Table(name = "recall")
class Recall(
    @Column(nullable = false, unique = true)
    val sourceSeq: String,
    reportNo: String?,
    productName: String,
    manufacturer: String?,
    productType: String?,
    reason: String?,
    expiryText: String?,
    seenAt: LocalDateTime,
    registeredAt: LocalDateTime? = null,
    grade: String? = null,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set

    var reportNo: String? = reportNo
        protected set

    @Column(nullable = false)
    var productName: String = productName
        protected set

    var manufacturer: String? = manufacturer
        protected set

    var productType: String? = productType
        protected set

    var reason: String? = reason
        protected set

    var expiryText: String? = expiryText
        protected set

    // 식약처 등록 시각(CRET_DTM). 소식 목록 정렬·날짜에 쓴다
    var registeredAt: LocalDateTime? = registeredAt
        protected set

    // 회수 등급 원문(1·2·3등급, 자율회수 등). 식약처가 새 값을 내도 수집이 깨지지 않게 enum으로 두지 않는다
    var grade: String? = grade
        protected set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var listStatus: RecallListStatus = RecallListStatus.LISTED
        protected set

    @Column(nullable = false)
    val firstSeenAt: LocalDateTime = seenAt

    @Column(nullable = false)
    var lastSeenAt: LocalDateTime = seenAt
        protected set

    // 연결된 제품(회수 1건 = 제품 1개). 제품 상세의 회수 이력과 회수 알림이 이걸로 찾는다
    var productId: Long? = null
        protected set

    @Enumerated(EnumType.STRING)
    var matchStatus: RecallMatchStatus? = null
        protected set

    // 제품에 연결된 시각. 발송 batch가 이 시각 전에 담긴 서랍에만 메일을 보낸다
    var matchedAt: LocalDateTime? = null
        protected set

    /** 신고번호가 같은 제품에 자동으로 연결한다. */
    fun autoMatch(productId: Long, at: LocalDateTime) {
        this.productId = productId
        matchStatus = RecallMatchStatus.AUTO_MATCHED
        matchedAt = at
    }

    /** 번호로 연결하지 못했다. 사람이 볼 후보가 있으면 검수 대기, 없으면 후보 없음. */
    fun needsReview(hasCandidates: Boolean) {
        matchStatus = if (hasCandidates) RecallMatchStatus.PENDING_REVIEW else RecallMatchStatus.NO_MATCH
    }

    /** 자동·확정으로 제품에 연결돼 있다. 연결 해제 대상이다. */
    val isLinked: Boolean
        get() = matchStatus == RecallMatchStatus.AUTO_MATCHED || matchStatus == RecallMatchStatus.CONFIRMED

    /** 관리자가 후보를 수락했다. 연결 시각이 수락 시각이라 그 전에 담긴 서랍에 알림이 간다. */
    fun confirm(productId: Long, at: LocalDateTime) {
        this.productId = productId
        matchStatus = RecallMatchStatus.CONFIRMED
        matchedAt = at
    }

    /** 관리자가 잘못된 연결을 풀었다. 남은 후보가 있으면 검수 대기로 돌아간다. 이미 보낸 메일은 되돌리지 않는다. */
    fun unlink(hasPendingCandidates: Boolean) {
        productId = null
        matchedAt = null
        needsReview(hasPendingCandidates)
    }

    /**
     * 이번 목록에 있었다. 원본 값이 고쳐졌을 수 있어 덮어쓰고, 빠졌던 건이면 다시 목록에 올린다.
     * 등록일은 null이면 덮어쓰지 않는다. 식약처가 형식을 바꿔 읽지 못한 날 이미 저장된 날짜가 지워지지 않게 한다.
     */
    fun seen(
        reportNo: String?,
        productName: String,
        manufacturer: String?,
        productType: String?,
        reason: String?,
        expiryText: String?,
        registeredAt: LocalDateTime?,
        grade: String?,
        at: LocalDateTime,
    ) {
        this.reportNo = reportNo
        this.productName = productName
        this.manufacturer = manufacturer
        this.productType = productType
        this.reason = reason
        this.expiryText = expiryText
        if (registeredAt != null) this.registeredAt = registeredAt
        this.grade = grade
        listStatus = RecallListStatus.LISTED
        lastSeenAt = at
    }

    companion object {
        // I0490 PRDLST_TYPE 값. 다른 식품 회수도 함께 오므로 서비스는 이 유형만 보여 준다
        const val HEALTH_FUNCTIONAL_FOOD = "건강기능식품"
    }

    /** 이번 목록에 없었다. 지우지 않고 상태만 바꾼다. */
    fun delist() {
        listStatus = RecallListStatus.DELISTED
    }
}
