package com.alkkuni.api.product

import com.alkkuni.core.product.ExportName
import org.hamcrest.Matchers.contains
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.math.BigDecimal

// 성분 사전 연결, 성분표 순서, 신고번호로 붙는 회수 이력을 실제 DB로 확인한다.
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class ProductDetailApiTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val jdbc: JdbcTemplate,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    private var seq = 0

    @BeforeEach
    fun clean() {
        jdbc.update("DELETE FROM product_ingredient")
        // 회수가 제품을 가리키므로(V28 recall.product_id) 회수를 먼저 지운다
        jdbc.update("DELETE FROM recall")
        jdbc.update("DELETE FROM product")
    }

    @Test
    fun `제품 정보와 성분표를 원문 순서대로 내보내고 같은 성분 행도 합치지 않는다`() {
        val id = product("멀티팩", reportNo = "2004001700001", precautions = "임산부는 섭취 주의")
        ingredient(id, "비타민 C", "100")
        ingredient(id, "아연", "5.95")
        ingredient(id, "아연", "2.55")
        ingredient(id, null, "3", rawName = "미확인성분X")

        mvc.get("/api/products/$id").andExpect {
            status { isOk() }
            header { string("Cache-Control", "max-age=60, public") }
            jsonPath("$.data.name") { value("멀티팩") }
            jsonPath("$.data.reportNo") { value("2004001700001") }
            jsonPath("$.data.precautions") { value("임산부는 섭취 주의") }
            jsonPath("$.data.ingredients[*].rawName") { value(contains("비타민 C", "아연", "아연", "미확인성분X")) }
            jsonPath("$.data.ingredients[1].dailyAmount") { value(5.95) }
            jsonPath("$.data.ingredients[3].ingredientId") { value(null as Any?) }
            jsonPath("$.data.ingredients[3].name") { value("미확인성분X") }
        }
    }

    @Test
    fun `브랜드를 붙인다`() {
        val id = product("ATOMY 아연").also { linkBrand(it, "애터미") }

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.brand.name") { value("애터미") }
        }
    }

    @Test
    fun `기능성 카테고리를 판정 순서(enum 순서)대로 붙인다`() {
        val id = product("눈피로 루테인")
        jdbc.update("INSERT INTO product_category (product_id, category) VALUES (?, 'FATIGUE'), (?, 'EYE')", id, id)

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.categories[*].code") { value(contains("EYE", "FATIGUE")) }
            jsonPath("$.data.categories[0].label") { value("눈") }
        }
    }

    @Test
    fun `수출용 여부를 붙인다`() {
        val id = product("석류미인(태국)")

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.exportOnly") { value(true) }
        }
    }

    @Test
    fun `이미지와 구매 링크가 없으면 null이다`() {
        val id = product("아연")

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.imageUrl") { value(null as Any?) }
            jsonPath("$.data.purchaseLink") { value(null as Any?) }
        }
    }

    @Test
    fun `이미지와 대표 구매 링크를 붙인다 - 상세 링크가 검색 링크보다 먼저, 같으면 최근 확인한 것`() {
        val id = product("아연").also { setImage(it, "https://image.example.com/a.jpg") }
        link(id, "SEARCH", "https://search.shopping.naver.com/search/all?query=a", "2026-11-21 10:00")
        link(id, "DETAIL", "https://naver.me/old", "2026-11-01 10:00")
        link(id, "DETAIL", "https://naver.me/new", "2026-11-20 10:00")

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.imageUrl") { value("https://image.example.com/a.jpg") }
            jsonPath("$.data.purchaseLink.store") { value("NAVER") }
            jsonPath("$.data.purchaseLink.type") { value("DETAIL") }
            jsonPath("$.data.purchaseLink.url") { value("https://naver.me/new") }
        }
    }

    @Test
    fun `https가 아닌 링크·이미지는 DB가 받지 않는다`() {
        val id = product("아연")

        assertThrows<DataIntegrityViolationException> { link(id, "DETAIL", "javascript:alert(1)", "2026-11-21 10:00") }
        // 쿠팡은 건강기능식품 링크 생성이 막혀 네이버로 바꿨다(V25, ADR-009)
        assertThrows<DataIntegrityViolationException> { link(id, "DETAIL", "https://link.coupang.com/a", "2026-11-21 10:00", store = "COUPANG") }
        assertThrows<DataIntegrityViolationException> { setImage(id, "http://image.example.com/a.jpg") }
    }

    @Test
    fun `사전에 연결된 성분은 사전 표시명을 쓴다`() {
        val id = product("A")
        ingredient(id, "아연", "8", rawName = "아연(Zn)")
        val displayName = jdbc.queryForObject("SELECT display_name FROM ingredient WHERE name = '아연'", String::class.java)

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.ingredients[0].name") { value(displayName) }
            jsonPath("$.data.ingredients[0].rawName") { value("아연(Zn)") }
        }
    }

    @Test
    fun `함량마다 기준 대비 %, 충족 여부, 상한 초과를 계산한다`() {
        // 아연(V11): 기준 8.5mg, 상한 35mg(2배 70mg 초과면 오류 의심)
        val id = product("A")
        ingredient(id, "아연", "4.25")
        ingredient(id, "아연", "8.5")
        ingredient(id, "아연", "100")
        ingredient(id, null, "3", rawName = "미확인성분X")

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.ingredients[*].referencePercent") { value(contains(50, 100, 1176, null)) }
            jsonPath("$.data.ingredients[*].meetsReference") { value(contains(false, true, null, null)) }
            jsonPath("$.data.ingredients[*].exceedsUpperLimit") { value(contains(false, false, true, false)) }
            // 화면이 "기준 8.5mg"을 함께 보여준다. 사전에 없는 성분은 null
            jsonPath("$.data.ingredients[0].referenceAmount") { value(8.5) }
            jsonPath("$.data.ingredients[0].referenceUnit") { value("mg") }
            jsonPath("$.data.ingredients[0].displayUnit") { value(null as Any?) }
            jsonPath("$.data.ingredients[3].referenceAmount") { value(null as Any?) }
        }
    }

    @Test
    fun `μg으로 보여줄 성분은 표시 단위를 함께 내려준다`() {
        val id = product("A")
        ingredient(id, "비타민 D", "0.01")

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.ingredients[0].displayUnit") { value("μg") }
            jsonPath("$.data.ingredients[0].dailyUnit") { value("mg") }
        }
    }

    @Test
    fun `매칭으로 이 제품에 연결된 회수만 붙는다`() {
        val id = product("메타그린 슬림업", reportNo = "20040017031282")
        val other = product("메타그린 슬림업", reportNo = "20040017031273")
        recall("20040017031282", "메타그린 슬림업", "초산에틸 검출", productId = id, matchStatus = "AUTO_MATCHED")
        // 사람이 확정한 회수도 붙는다. 목록에서 빠진 회수도 이력으로 남긴다
        recall(null, "메타그린 슬림업", "초산에틸 검출(재검사)", listStatus = "DELISTED", productId = id, matchStatus = "CONFIRMED")
        // 이름이 같아도 다른 제품에 연결된 회수는 붙지 않는다
        recall("20040017031273", "메타그린 슬림업", "다른 품목", productId = other, matchStatus = "AUTO_MATCHED")
        // 검수 대기(후보만 있음)는 아직 이 제품의 회수가 아니다
        recall(null, "메타그린 슬림업", "검수 대기", matchStatus = "PENDING_REVIEW")
        // 번호가 같아도 매칭 전이면 붙지 않는다(배포 때 V28이 연결하고, 그 뒤는 매일 수집 끝에 연결한다)
        recall("20040017031282", "메타그린 슬림업", "매칭 전")

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.recalls[*].reason") { value(contains("초산에틸 검출", "초산에틸 검출(재검사)")) }
            jsonPath("$.data.recalls[1].listStatus") { value("DELISTED") }
        }
    }

    @Test
    fun `회수가 없으면 빈 목록이다`() {
        val id = product("A")

        mvc.get("/api/products/$id").andExpect {
            jsonPath("$.data.recalls.length()") { value(0) }
            jsonPath("$.data.ingredients.length()") { value(0) }
        }
    }

    @Test
    fun `없거나 삭제된 제품은 404다`() {
        val deleted = product("B", status = "DELETED")

        listOf("999999", "$deleted").forEach { id ->
            mvc.get("/api/products/$id").andExpect {
                status { isNotFound() }
                jsonPath("$.error.code") { value("PRODUCT_NOT_FOUND") }
                header { string("Cache-Control", containsString("no-store")) } // 오류는 캐시하지 않는다(Spring Security 기본 헤더)
            }
        }
    }

    @Test
    fun `숫자가 아닌 id는 400이고 compare 경로는 상세로 잡히지 않는다`() {
        mvc.get("/api/products/abc").andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
        }
        // ids 없이 /compare를 부르면 상세의 타입 변환 실패가 아니라 비교의 파라미터 누락으로 400이다
        mvc.get("/api/products/compare").andExpect {
            status { isBadRequest() }
        }
    }

    @Test
    fun `sitemap 목록은 검색에 나오는 제품 중 판매 추정이거나 상세 구매 링크가 있는 제품의 id만 낸다`() {
        fun sale(id: Long, qty: Long? = 10, intake: String? = "1일 1회", exportOnly: Boolean = false, raw: Boolean = false) =
            jdbc.update(
                "UPDATE product SET production_qty = ?, intake_method = ?, export_only = ?, raw_material = ? WHERE id = ?",
                qty, intake, exportOnly, raw, id,
            )
        val a = product("판매 A").also { sale(it) }
        product("생산 0").also { sale(it, qty = 0) }
        product("실적 없음").also { sale(it, qty = null) }
        product("섭취방법 없음").also { sale(it, intake = null) }
        product("섭취방법 빈칸").also { sale(it, intake = " ") }
        product("수출 전용").also { sale(it, exportOnly = true) }
        product("원료").also { sale(it, raw = true) }
        product("삭제된 제품", status = "DELETED").also { sale(it) }
        val b = product("판매 B").also { sale(it) }
        // 구매 링크: 상세 링크만 판매처를 확인한 근거다. 수출 전용은 링크가 있어도 뺀다
        val linked = product("실적 없음·상세 링크").also { sale(it, qty = null); link(it, "DETAIL", "https://a.example/1", "2026-11-20") }
        product("실적 없음·검색 링크").also { sale(it, qty = null); link(it, "SEARCH", "https://a.example/2", "2026-11-20") }
        product("수출 전용·상세 링크").also { sale(it, exportOnly = true); link(it, "DETAIL", "https://a.example/3", "2026-11-20") }

        mvc.get("/api/products/sitemap").andExpect {
            status { isOk() }
            header { string("Cache-Control", "max-age=60, public") }
            jsonPath("$.data") { value(contains(a.toInt(), b.toInt(), linked.toInt())) }
        }
    }

    private fun setImage(productId: Long, url: String) {
        jdbc.update("UPDATE product SET image_url = ? WHERE id = ?", url, productId)
    }

    private fun link(productId: Long, type: String, url: String, checkedAt: String, store: String = "NAVER") {
        jdbc.update(
            "INSERT INTO shopping_link (product_id, store, type, url, checked_at) VALUES (?, ?, ?, ?, ?::timestamp)",
            productId, store, type, url, checkedAt,
        )
    }

    private fun linkBrand(productId: Long, brandName: String) {
        jdbc.update("UPDATE product SET brand_id = (SELECT id FROM brand WHERE name = ?) WHERE id = ?", brandName, productId)
    }

    private fun product(
        name: String,
        reportNo: String = "R${seq++}",
        status: String = "ACTIVE",
        precautions: String? = null,
    ): Long = jdbc.queryForObject(
        """
        INSERT INTO product (report_no, name, raw_material, status, parse_status, parser_version, precautions, export_only)
        VALUES (?, ?, false, ?, 'PARSED', '1', ?, ?) RETURNING id
        """,
        Long::class.java,
        reportNo, name, status, precautions, ExportName.isExportOnly(name),
    )!!

    private fun ingredient(productId: Long, ingredientName: String?, dailyAmount: String, rawName: String = ingredientName!!) {
        jdbc.update(
            """
            INSERT INTO product_ingredient (product_id, ingredient_id, raw_name, amount, unit, basis_amount, basis_unit,
                                            extraction_method, parser_version, daily_amount, daily_unit)
            VALUES (?, (SELECT id FROM ingredient WHERE name = ?), ?, ?, 'mg', 1, '일', 'RULE', '1', ?, 'mg')
            """,
            productId, ingredientName, rawName, BigDecimal(dailyAmount), BigDecimal(dailyAmount),
        )
    }

    private fun recall(
        reportNo: String?,
        productName: String,
        reason: String,
        listStatus: String = "LISTED",
        productType: String = "건강기능식품",
        productId: Long? = null,
        matchStatus: String? = null,
    ) {
        jdbc.update(
            """
            INSERT INTO recall (source_seq, report_no, product_name, product_type, reason, list_status, first_seen_at, last_seen_at,
                                product_id, match_status, matched_at)
            VALUES (?, ?, ?, ?, ?, ?, now(), now(), ?, ?, CASE WHEN ?::bigint IS NULL THEN NULL ELSE now() END)
            """,
            "S${seq++}", reportNo, productName, productType, reason, listStatus, productId, matchStatus, productId,
        )
    }
}
