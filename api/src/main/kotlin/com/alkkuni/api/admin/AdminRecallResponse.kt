package com.alkkuni.api.admin

import java.math.BigDecimal
import java.time.LocalDateTime

// 관리자 검수 화면 탭. LINKED는 자동 연결(AUTO_MATCHED)과 확정(CONFIRMED)을 합친다
enum class AdminRecallFilter { PENDING_REVIEW, NO_MATCH, LINKED }

data class AdminRecallListResponse(val items: List<AdminRecallItem>)

data class AdminRecallItem(
    val id: Long,
    val productName: String,
    val manufacturer: String?,
    val reportNo: String?,
    val reason: String?,
    val expiryText: String?,
    val registeredAt: LocalDateTime?,
    val grade: String?,
    val listStatus: String,
    val matchStatus: String?,
    val matchedAt: LocalDateTime?,
    val linkedProduct: AdminProductRef?,
    // 대기(PENDING) 후보만, 유사도 높은 순
    val candidates: List<AdminCandidate>,
)

data class AdminProductRef(val id: Long, val name: String, val manufacturer: String?, val reportNo: String?)

data class AdminCandidate(val id: Long, val score: BigDecimal, val product: AdminProductRef)
