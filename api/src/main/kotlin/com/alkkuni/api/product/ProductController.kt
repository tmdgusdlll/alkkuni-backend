package com.alkkuni.api.product

import com.alkkuni.api.common.ApiResponse
import com.alkkuni.api.common.PUBLIC_CACHE
import com.alkkuni.core.product.repository.ProductRepository
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal

@RestController
@RequestMapping("/api/products")
class ProductController(
    private val searchService: ProductSearchService,
    private val compareService: ProductCompareService,
    private val detailService: ProductDetailService,
    private val exploreService: ProductExploreService,
    private val productRepository: ProductRepository,
) {

    // 공개 조회라 성공 응답만 60초 캐시한다(PLANNING.md "캐시"). 에러 응답은 GlobalExceptionHandler가 만들어 헤더가 붙지 않는다.
    @GetMapping
    fun search(
        @RequestParam @NotBlank(message = "검색어를 입력해 주세요.") @Size(max = 100, message = "100자 이하로 입력해 주세요.") q: String,
        @RequestParam(defaultValue = "relevance") sort: String,
        // all(기본, 수출용은 뒤로), domestic(국내용만), export(수출용만)
        @RequestParam(defaultValue = "all") market: String,
        @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) page: Int,
        @RequestParam(defaultValue = "20") @Min(1) @Max(50) size: Int,
    ): ResponseEntity<ApiResponse<ProductSearchResponse>> =
        ResponseEntity.ok()
            .cacheControl(PUBLIC_CACHE)
            .body(ApiResponse.ok(searchService.search(q, sort, market, page, size)))

    // ids=1,2,3. 개수·중복 검사는 서비스에서 한다.
    @GetMapping("/compare")
    fun compare(@RequestParam ids: List<Long?>): ResponseEntity<ApiResponse<ProductCompareResponse>> =
        ResponseEntity.ok()
            .cacheControl(PUBLIC_CACHE)
            .body(ApiResponse.ok(compareService.compare(ids)))

    // 성분별 제품 목록. category=EYE(기능성 카테고리 하나, 카테고리 목록 API의 code)만으로도 부를 수 있다(성분·카테고리 중 하나는 필수).
    // ingredient=1,2(모두 포함), exclude=3(하나라도 들면 제외), form=정,캡슐, brand=4,5(그중 하나, 브랜드 목록 API의 id).
    // min·max는 기준 성분의 1일 함량 범위이고 단위는 응답 ingredients[].defaultUnit(없으면 mg 등 저장 단위)이다.
    // meetsReference=true면 고른 성분 모두 1일 기준값 이상인 제품만 낸다. 기준값 유무는 성분 목록 API의 referenceAmount로 안다.
    @GetMapping("/explore")
    fun explore(
        @RequestParam(required = false) ingredient: List<Long?>?,
        @RequestParam(required = false) category: String?,
        @RequestParam(required = false) exclude: List<Long?>?,
        @RequestParam(required = false) form: List<String>?,
        @RequestParam(required = false) brand: List<Long?>?,
        @RequestParam(required = false) @PositiveOrZero @DecimalMax(MAX_AMOUNT) min: BigDecimal?,
        @RequestParam(required = false) @PositiveOrZero @DecimalMax(MAX_AMOUNT) max: BigDecimal?,
        @RequestParam(defaultValue = "false") meetsReference: Boolean,
        @RequestParam(defaultValue = "all") market: String,
        // true면 판매 추정·구매 링크 있는 제품만, 링크 있는 제품 먼저(메인 인기 성분 카드용)
        @RequestParam(defaultValue = "false") onSale: Boolean,
        // 없으면 성분이 있을 때 amount, 카테고리만 있을 때 latest
        @RequestParam(required = false) sort: String?,
        @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) page: Int,
        @RequestParam(defaultValue = "20") @Min(1) @Max(50) size: Int,
    ): ResponseEntity<ApiResponse<ProductExploreResponse>> =
        ResponseEntity.ok()
            .cacheControl(PUBLIC_CACHE)
            .body(ApiResponse.ok(exploreService.explore(ingredient.orEmpty(), category, exclude.orEmpty(), form.orEmpty(), brand.orEmpty(), min, max, meetsReference, market, onSale, sort, page, size)))

    // 프론트 sitemap.xml에 넣을 제품 id(판매 중으로 보는 제품만, 1만여 개). 검색 엔진에 처음 알릴 상세 페이지를 고른다.
    // ponytail: 한 번에 다 준다. sitemap 한 파일 한도가 5만 URL이라, 전체 제품으로 넓힐 때 페이지를 나눈다(PROGRESS "다음 할 일").
    // 응답은 숫자 배열이다. 수정일 같은 값이 필요해지면 이 모양을 바꾸지 말고 새 엔드포인트로 더한다(프론트가 숫자로 읽는다).
    @GetMapping("/sitemap")
    fun sitemap(): ResponseEntity<ApiResponse<List<Long>>> =
        ResponseEntity.ok()
            .cacheControl(PUBLIC_CACHE)
            .body(ApiResponse.ok(productRepository.findOnSaleIds()))

    // 숫자가 아닌 id는 타입 변환 실패로 400이 된다. /compare·/explore·/sitemap은 리터럴 경로라 이 매핑보다 먼저 잡힌다.
    @GetMapping("/{id}")
    fun detail(@PathVariable id: Long): ResponseEntity<ApiResponse<ProductDetailResponse>> =
        ResponseEntity.ok()
            .cacheControl(PUBLIC_CACHE)
            .body(ApiResponse.ok(detailService.detail(id)))

    companion object {
        // ponytail: OFFSET 페이지네이션. 깊은 페이지는 앞 행을 모두 읽으므로 상한을 둔다. 무한 스크롤이 필요해지면 키셋으로 바꾼다.
        private const val MAX_PAGE = 500L

        // 함량 범위 상한. 균수(CFU)가 1일 수천억(1e11)대라 넉넉히 두되, PostgreSQL numeric을 넘는 값("1e999999999")이 500이 되지 않게 막는다.
        private const val MAX_AMOUNT = "1E15"

    }
}
