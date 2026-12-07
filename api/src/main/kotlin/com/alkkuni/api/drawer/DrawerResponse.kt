package com.alkkuni.api.drawer

import com.alkkuni.api.brand.BrandRef
import com.alkkuni.core.product.entity.Product
import com.alkkuni.core.product.enums.ProductStatus
import java.time.LocalDateTime

data class DrawerResponse(
    val items: List<DrawerItemResponse>,
    val limit: Int,
)

// 목록에는 사진·이름·브랜드만 둔다. 자세한 정보는 상세 화면(/products/{productId})에서 본다.
data class DrawerItemResponse(
    val productId: Long,
    val name: String,
    val brand: BrandRef?,
    // 없으면 null이고 화면은 제형(form) 아이콘을 보여준다(검색 응답과 같다)
    val form: String?,
    val imageUrl: String?,
    // 공개된 최신 연도 생산실적이 있는지. false면 화면이 "최근 생산 실적이 없는 제품이에요"를 단다.
    // "판매 중단"이라고 단정하지 않는다(판매 추정 정밀도 84%, 2026-12-07 정함).
    val recentlyProduced: Boolean,
    // 식약처 목록에서 빠진 제품. 상세 API가 404라 화면은 상세로 넘어가지 않고 "식약처 목록에서 빠진 제품이에요"를 단다.
    val delisted: Boolean,
    val addedAt: LocalDateTime,
)

// ponytail: 실적을 받기 전 신고된 신제품도 recentlyProduced=false다. 신제품 안내가 따로 필요하면 salesTier의 신제품 조건을 가져온다.
fun Product.toDrawerItemResponse(brand: BrandRef?, addedAt: LocalDateTime) = DrawerItemResponse(
    productId = requireNotNull(id),
    name = name,
    brand = brand,
    form = form,
    imageUrl = imageUrl,
    recentlyProduced = (productionQty ?: 0) > 0,
    delisted = status != ProductStatus.ACTIVE,
    addedAt = addedAt,
)
