package com.alkkuni.api.drawer

import com.alkkuni.api.brand.BrandRef
import com.alkkuni.core.ingredient.entity.Ingredient
import com.alkkuni.core.product.entity.Product
import com.alkkuni.core.product.entity.ProductIngredient
import com.alkkuni.core.product.enums.BasisCheck
import com.alkkuni.core.product.enums.ParseStatus
import com.alkkuni.core.product.enums.ProductStatus
import java.math.BigDecimal
import java.time.LocalDateTime

data class DrawerResponse(
    val items: List<DrawerItemResponse>,
    val limit: Int,
)

// 목록에는 사진·이름·브랜드·첫 성분만 둔다. 자세한 정보는 상세 화면(/products/{productId})에서 본다.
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
    // 카드 둘째 줄 "비타민 C 1,000mg 외 N종". 성분표 첫 행이고, 성분표가 비었으면 null
    val mainIngredient: DrawerIngredient?,
    // 서로 다른 성분 수(같은 성분 행이 여러 개여도 한 종). 화면은 "외 (이 값 - 1)종"
    val ingredientCount: Int,
    // mainIngredient 함량이 하루치인지(DAILY·PER_SERVING). 그 밖이면 성분표 기준량당 값이라 화면이 "표시 기준량"을 붙인다(검색 카드와 같다)
    val basisCheck: BasisCheck?,
    val addedAt: LocalDateTime,
)

data class DrawerIngredient(
    val name: String,
    // 1일 함량. 계산하지 못했거나 틀릴 수 있는 값(검수 대기 제품, 상한 2배 초과)이면 null이고 화면은 이름만 보여준다.
    // 상세처럼 경고 배지를 달 자리가 카드에 없어서다. 하루치인지 확인 못 한 값은 basisCheck로 "표시 기준량"을 붙여 보여준다.
    val dailyAmount: BigDecimal?,
    val dailyUnit: String?,
    // 화면 표시 단위("μg"). 상세 응답과 같다
    val displayUnit: String?,
)

// ponytail: 실적을 받기 전 신고된 신제품도 recentlyProduced=false다. 신제품 안내가 따로 필요하면 salesTier의 신제품 조건을 가져온다.
fun Product.toDrawerItemResponse(
    brand: BrandRef?,
    mainIngredient: DrawerIngredient?,
    ingredientCount: Int,
    addedAt: LocalDateTime,
) = DrawerItemResponse(
    productId = requireNotNull(id),
    name = name,
    brand = brand,
    form = form,
    imageUrl = imageUrl,
    recentlyProduced = (productionQty ?: 0) > 0,
    delisted = status != ProductStatus.ACTIVE,
    mainIngredient = mainIngredient,
    ingredientCount = ingredientCount,
    basisCheck = basisCheck,
    addedAt = addedAt,
)

fun ProductIngredient.toDrawerIngredient(ingredient: Ingredient?, parseStatus: ParseStatus): DrawerIngredient {
    val trusted = parseStatus != ParseStatus.NEEDS_REVIEW && ingredient?.exceedsUpperLimit(dailyAmount, dailyUnit) != true
    return DrawerIngredient(
        name = ingredient?.displayName ?: rawName,
        dailyAmount = dailyAmount.takeIf { trusted },
        dailyUnit = dailyUnit.takeIf { trusted && dailyAmount != null },
        displayUnit = ingredient?.displayUnit,
    )
}
