package com.alkkuni.core.product.repository

import com.alkkuni.core.product.entity.Product
import com.alkkuni.core.product.enums.ProductStatus
import com.linecorp.kotlinjdsl.support.spring.data.jpa.repository.KotlinJdslJpqlExecutor
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

// KotlinJdslJpqlExecutor: 성분별 제품 목록(ProductExploreRepository)의 동적 쿼리를 실행한다.
interface ProductRepository : JpaRepository<Product, Long>, KotlinJdslJpqlExecutor {
    // 수집 배치가 페이지(1000건) 단위로 기존 제품을 한 번에 읽는다.
    fun findAllByReportNoIn(reportNos: Collection<String>): List<Product>

    // 저장된 생산실적의 최신 연도(판매 추정 단계의 기준). production_year는 엔티티에 매핑하지 않아 네이티브로 읽는다. 실적을 받기 전이면 null.
    @Query("SELECT max(production_year) FROM product", nativeQuery = true)
    fun findMaxProductionYear(): Int?

    // 메인 통계의 수록 제품 수. 검색·목록과 같은 조건(ACTIVE, 원료 제외, 국내·수출 모두)으로 센다.
    fun countByStatusAndRawMaterialFalse(status: ProductStatus): Long

    // sitemap에 넣을 제품 id. 검색·목록에 나오는 제품(ACTIVE, 원료 제외) 중 판매 중으로 보는 제품만 고른다.
    // 조건은 성분별 목록의 onSale(ProductExploreRepository.predicates)과 같다(둘을 같이 고친다): 수출 전용이 아니고,
    // 판매 추정(생산실적 > 0·섭취방법 있음)이거나 상세 구매 링크가 있다. 섭취방법이 NULL이면 trim 비교가 NULL이라 빠진다.
    @Query(
        """
        SELECT p.id FROM Product p
        WHERE p.status = com.alkkuni.core.product.enums.ProductStatus.ACTIVE AND p.rawMaterial = false
          AND p.exportOnly = false
          AND (
            (p.productionQty > 0 AND trim(p.intakeMethod) <> '')
            OR EXISTS (
              SELECT 1 FROM ShoppingLink l
              WHERE l.productId = p.id AND l.type = com.alkkuni.core.product.enums.LinkType.DETAIL
            )
          )
        ORDER BY p.id
        """,
    )
    fun findOnSaleIds(): List<Long>
}
