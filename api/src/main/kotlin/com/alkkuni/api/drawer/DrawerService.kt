package com.alkkuni.api.drawer

import com.alkkuni.api.brand.refsOf
import com.alkkuni.api.common.ApiException
import com.alkkuni.api.common.ErrorCode
import com.alkkuni.core.brand.repository.BrandRepository
import com.alkkuni.core.drawer.entity.DrawerItem
import com.alkkuni.core.drawer.repository.DrawerItemRepository
import com.alkkuni.core.ingredient.IngredientName
import com.alkkuni.core.ingredient.repository.IngredientRepository
import com.alkkuni.core.member.repository.MemberRepository
import com.alkkuni.core.product.enums.ProductStatus
import com.alkkuni.core.product.repository.ProductIngredientRepository
import com.alkkuni.core.product.repository.ProductRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

/**
 * 서랍(3단계 B). 담기·빼기는 여러 번 눌러도 결과가 같다(이미 담긴 제품을 다시 담거나 없는 제품을 빼도 성공).
 */
@Service
class DrawerService(
    private val drawerItemRepository: DrawerItemRepository,
    private val memberRepository: MemberRepository,
    private val productRepository: ProductRepository,
    private val brandRepository: BrandRepository,
    private val productIngredientRepository: ProductIngredientRepository,
    private val ingredientRepository: IngredientRepository,
    private val clock: Clock,
) {

    @Transactional(readOnly = true)
    fun list(memberId: Long): DrawerResponse {
        // 세션은 남았는데 회원이 지워졌으면(탈퇴 직후) /api/me와 같이 비로그인으로 본다. 빈 서랍을 주면 화면 상태가 엇갈린다.
        if (!memberRepository.existsById(memberId)) throw ApiException(ErrorCode.UNAUTHORIZED)
        val items = drawerItemRepository.findAllByMemberIdOrderByCreatedAtDescIdDesc(memberId)
        val products = productRepository.findAllById(items.map { it.productId }).associateBy { requireNotNull(it.id) }
        val brands = brandRepository.refsOf(products.values.map { it.brandId })
        // 성분표 순서(id) 그대로. 최대 LIMIT개 제품이라 한 번에 읽는다
        val rows = productIngredientRepository.findAllByProductIdInOrderById(products.keys).groupBy { it.productId }
        val dict = ingredientRepository.findAllById(rows.values.flatten().mapNotNull { it.ingredientId }.toSet()).associateBy { it.id }
        // product_id는 FK라 제품이 없을 수 없다
        val responses = items.map { item ->
            val product = products.getValue(item.productId)
            val productRows = rows[item.productId].orEmpty()
            product.toDrawerItemResponse(
                brand = product.brandId?.let(brands::get),
                mainIngredient = productRows.firstOrNull()?.let { it.toDrawerIngredient(it.ingredientId?.let(dict::get), product.parseStatus) },
                // 비교 화면과 같은 묶음 키: 사전 id, 없으면 정규화한 원문 이름
                ingredientCount = productRows.distinctBy { it.ingredientId ?: IngredientName.normalize(it.rawName) }.size,
                addedAt = item.createdAt,
            )
        }
        return DrawerResponse(responses, LIMIT)
    }

    @Transactional
    fun add(memberId: Long, productId: Long) {
        // 회원 행을 잠가 같은 회원의 담기를 줄 세운다. 세션은 남았는데 회원이 지워졌으면(탈퇴 직후) 비로그인으로 본다.
        memberRepository.findForUpdate(memberId) ?: throw ApiException(ErrorCode.UNAUTHORIZED)
        if (drawerItemRepository.existsByMemberIdAndProductId(memberId, productId)) return
        // 식약처 목록에서 빠진 제품은 검색·상세에 안 나오므로 새로 담지 않는다. 이미 담긴 것은 목록에 남는다.
        productRepository.findByIdOrNull(productId)?.takeIf { it.status == ProductStatus.ACTIVE }
            ?: throw ApiException(ErrorCode.PRODUCT_NOT_FOUND)
        if (drawerItemRepository.countByMemberId(memberId) >= LIMIT) throw ApiException(ErrorCode.DRAWER_FULL)
        drawerItemRepository.save(DrawerItem(memberId, productId, LocalDateTime.now(clock)))
    }

    @Transactional
    fun remove(memberId: Long, productId: Long) {
        drawerItemRepository.deleteByMemberIdAndProductId(memberId, productId)
    }

    companion object {
        // 회원당 담을 수 있는 제품 수(2026-12-07 정함). 늘릴 때는 이 값만 바꾼다. 응답에도 실어 화면이 "3/20"을 그린다.
        const val LIMIT = 20
    }
}
