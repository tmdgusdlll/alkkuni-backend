package com.alkkuni.api.product

import com.alkkuni.core.product.ExportName
import org.hamcrest.Matchers.contains
import org.hamcrest.Matchers.containsInAnyOrder
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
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
import java.time.LocalDate

// JDSL이 만든 JPQL(EXISTS, ORDER BY 서브쿼리, NULLS LAST)이 Hibernate·PostgreSQL에서 의도대로 도는지가 핵심이라 실제 DB로 확인한다.
// 성분 사전(V7)과 주 단위(V10)는 마이그레이션 데이터를 그대로 쓴다.
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class ProductExploreApiTest(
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
        jdbc.update("DELETE FROM shopping_link")
        jdbc.update("DELETE FROM product_ingredient")
        jdbc.update("DELETE FROM product")
    }

    @Test
    fun `고른 성분이 모두 든 제품만 나오고 제외 성분이 든 제품은 빠진다`() {
        val both = product("A").also { has(it, "아연", "8"); has(it, "셀레늄", "0.05") }
        product("B").also { has(it, "아연", "10") } // 셀레늄 없음
        product("C").also { has(it, "아연", "9"); has(it, "셀레늄", "0.05"); has(it, "철", "12") } // 철 제외

        mvc.get("/api/products/explore") {
            param("ingredient", "${id("아연")},${id("셀레늄")}")
            param("exclude", "${id("철")}")
        }.andExpect {
            status { isOk() }
            jsonPath("$.data.totalCount") { value(1) }
            jsonPath("$.data.items[*].id") { value(contains(both.toInt())) }
            // 고른 성분 순서대로 함량 열이 붙는다.
            jsonPath("$.data.items[0].amounts[*].ingredientId") { value(contains(id("아연").toInt(), id("셀레늄").toInt())) }
            jsonPath("$.data.items[0].amounts[0].values[0].dailyAmount") { value(8) }
        }
    }

    @Test
    fun `원료 품목과 삭제된 제품은 빠지고 제형으로 거를 수 있다`() {
        val tablet = product("A", form = "정").also { has(it, "아연", "8") }
        val capsule = product("B", form = "캡슐").also { has(it, "아연", "8") }
        product("C", form = "분말").also { has(it, "아연", "8") }
        product("D", form = "정", rawMaterial = true).also { has(it, "아연", "8") }
        product("E", form = "정", status = "DELETED").also { has(it, "아연", "8") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("form", "정,캡슐") }.andExpect {
            jsonPath("$.data.totalCount") { value(2) }
            jsonPath("$.data.items[*].id") { value(containsInAnyOrder(tablet.toInt(), capsule.toInt())) }
        }
        // 제형은 성분 개수 제한(5개)과 별개다. 6개를 골라도 된다.
        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("form", "정,캡슐,분말,액상,환,과립") }.andExpect {
            status { isOk() }
            jsonPath("$.data.totalCount") { value(3) }
        }
    }

    @Test
    fun `함량순은 주 단위 값, 다른 단위 값, 모르는 값 순이다`() {
        // 엽산 주 단위는 mg DFE(V10). mg 행은 숫자가 커도 mg DFE 행 뒤에 따로 정렬한다.
        val dfeLow = product("A").also { has(it, "엽산", "0.4", "mg DFE") }
        val mgHigh = product("B").also { has(it, "엽산", "0.9", "mg") }
        val unknown = product("C").also { has(it, "엽산", null) }
        val dfeHigh = product("D").also { has(it, "엽산", "0.8", "mg DFE") }
        val mgLow = product("E").also { has(it, "엽산", "0.6", "mg") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("엽산")}") }.andExpect {
            jsonPath("$.data.items[*].id") {
                value(contains(dfeHigh.toInt(), dfeLow.toInt(), mgHigh.toInt(), mgLow.toInt(), unknown.toInt()))
            }
            jsonPath("$.data.ingredients[0].defaultUnit") { value("mg DFE") }
            // 저장은 mg DFE, 화면은 μg DFE로 보여준다(V22)
            jsonPath("$.data.ingredients[0].displayUnit") { value("μg") }
            jsonPath("$.data.items[2].amounts[0].values[0].dailyUnit") { value("mg") }
        }
    }

    @Test
    fun `같은 성분 행이 여러 개면 정렬은 주 단위 최댓값으로 하고 응답에는 모두 원문 순서로 낸다`() {
        // 주 단위 최댓값은 0.3이다. mg 행 0.9가 커도 0.5 mg DFE 제품보다 뒤에 온다.
        val multi = product("A").also {
            has(it, "엽산", "0.2", "mg DFE")
            has(it, "엽산", "0.9", "mg")
            has(it, "엽산", "0.3", "mg DFE")
        }
        val single = product("B").also { has(it, "엽산", "0.5", "mg DFE") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("엽산")}") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(single.toInt(), multi.toInt())) }
            jsonPath("$.data.items[1].amounts[0].values[*].dailyAmount") { value(contains(0.2, 0.9, 0.3)) }
        }
    }

    @Test
    fun `1일 함량을 모르는 행은 원문 값을 함께 낸다`() {
        product("A").also { has(it, "아연", null) }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.items[0].amounts[0].values[0].dailyAmount") { value(null as Any?) }
            jsonPath("$.data.items[0].amounts[0].values[0].amount") { value(1) }
            jsonPath("$.data.items[0].amounts[0].values[0].unit") { value("mg") }
        }
    }

    @Test
    fun `다른 단위 묶음 안에서는 단위별로 나눠 정렬한다`() {
        // 비타민 A 주 단위는 mg RAE. mg RE와 mg는 서로 비교하지 않고 단위 내림차순(mg RE → mg)으로 묶는다.
        val re = product("A").also { has(it, "비타민 A", "0.7", "mg RE") }
        val mg = product("B").also { has(it, "비타민 A", "1.0", "mg") }
        val rae = product("C").also { has(it, "비타민 A", "0.1", "mg RAE") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("비타민 A")}") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(rae.toInt(), re.toInt(), mg.toInt())) }
        }
    }

    @Test
    fun `함량 범위는 기준 성분의 주 단위 값에만 걸린다`() {
        val inRange = product("A").also { has(it, "엽산", "0.5", "mg DFE"); has(it, "아연", "1") }
        product("B").also { has(it, "엽산", "0.9", "mg DFE"); has(it, "아연", "1") } // 범위 밖
        product("C").also { has(it, "엽산", "0.5", "mg"); has(it, "아연", "1") } // 다른 단위
        product("D").also { has(it, "엽산", null); has(it, "아연", "1") } // 모름

        // 기준 성분을 sort=amount:{엽산}으로 고른다. 첫 성분(아연)이 아니어도 된다.
        mvc.get("/api/products/explore") {
            param("ingredient", "${id("아연")},${id("엽산")}")
            param("sort", "amount:${id("엽산")}")
            param("min", "0.4")
            param("max", "0.6")
        }.andExpect {
            jsonPath("$.data.baseIngredientId") { value(id("엽산").toInt()) }
            jsonPath("$.data.totalCount") { value(1) }
            jsonPath("$.data.items[*].id") { value(contains(inRange.toInt())) }
        }
    }

    @Test
    fun `함량순에서 상한 2배를 넘는 오류 의심 값은 정렬에 쓰지 않는다`() {
        // 아연(V11): 상한 35mg, 2배 70mg 초과면 오류 의심. 오류 의심 값만 있는 제품은 모르는 값처럼 뒤로 간다.
        val suspect = product("A").also { has(it, "아연", "90") }
        val margin = product("B").also { has(it, "아연", "70") }
        val low = product("C").also { has(it, "아연", "10") }
        // 엽산(V11): 상한 1.7mg DFE, 2배 3.4 초과면 오류 의심. 주 단위 값이 의심이면 다른 단위(mg) 값으로 정렬한다.
        val folSuspect = product("D").also { has(it, "엽산", "3.5", "mg DFE"); has(it, "엽산", "0.5", "mg") }
        val folMg = product("E").also { has(it, "엽산", "0.6", "mg") }
        val folDfe = product("F").also { has(it, "엽산", "0.4", "mg DFE") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(margin.toInt(), low.toInt(), suspect.toInt())) }
        }
        mvc.get("/api/products/explore") { param("ingredient", "${id("엽산")}") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(folDfe.toInt(), folMg.toInt(), folSuspect.toInt())) }
        }
    }

    @Test
    fun `주 단위가 없는 성분은 단위를 가리지 않고 숫자로 정렬한다`() {
        val low = product("A").also { has(it, "아연", "3") }
        val high = product("B").also { has(it, "아연", "15") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(high.toInt(), low.toInt())) }
            jsonPath("$.data.ingredients[0].defaultUnit") { value(null as Any?) }
        }
    }

    @Test
    fun `기준 충족은 고른 성분 모두 1일 함량이 기준값 이상인 제품만 남긴다`() {
        // 기준값(V11): 아연 8.5mg, 엽산 0.4mg DFE. 엽산 mg 행은 환산 표기만 빠진 단위라 상한 판정과 같이 비교한다.
        val meets = product("A").also { has(it, "아연", "8.5"); has(it, "엽산", "0.4", "mg DFE") }
        val plainMg = product("B").also { has(it, "아연", "10"); has(it, "엽산", "0.5", "mg") }
        // 같은 성분 행이 여러 개면 하나라도 기준 이상이면 충족이다.
        val multi = product("C").also { has(it, "아연", "1"); has(it, "아연", "9"); has(it, "엽산", "0.4", "mg DFE") }
        product("D").also { has(it, "아연", "8"); has(it, "엽산", "0.4", "mg DFE") } // 아연 미달
        product("E").also { has(it, "아연", "9"); has(it, "엽산", null) } // 엽산 모름
        // 아연 상한 35mg의 2배를 넘는 값은 표기 오류로 의심해 충족 근거로 쓰지 않는다.
        product("F").also { has(it, "아연", "80"); has(it, "엽산", "0.4", "mg DFE") }

        mvc.get("/api/products/explore") {
            param("ingredient", "${id("아연")},${id("엽산")}")
            param("meetsReference", "true")
        }.andExpect {
            status { isOk() }
            jsonPath("$.data.totalCount") { value(3) }
            jsonPath("$.data.items[*].id") { value(containsInAnyOrder(meets.toInt(), plainMg.toInt(), multi.toInt())) }
        }
        // 끄면 거르지 않는다.
        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")},${id("엽산")}") }.andExpect {
            jsonPath("$.data.totalCount") { value(6) }
        }
    }

    @Test
    fun `함량 행의 충족 여부는 기준 충족 필터와 같은 규칙이고 오류 의심 값은 판정하지 않는다`() {
        val ok = product("A").also { has(it, "아연", "9") }
        val suspect = product("B").also { has(it, "아연", "80") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.ingredients[0].referenceAmount") { value(8.5) }
            jsonPath("$.data.ingredients[0].referenceUnit") { value("mg") }
            jsonPath("$.data.items[?(@.id == $ok)].amounts[0].values[0].meetsReference") { value(contains(true)) }
            jsonPath("$.data.items[?(@.id == $suspect)].amounts[0].values[0].meetsReference") { value(contains(null as Any?)) }
            jsonPath("$.data.items[?(@.id == $suspect)].amounts[0].values[0].exceedsUpperLimit") { value(contains(true)) }
        }
    }

    @Test
    fun `기준값이 없는 성분을 고르고 기준 충족을 켜면 400이다`() {
        val noRef = jdbc.queryForObject("SELECT id FROM ingredient WHERE reference_amount IS NULL ORDER BY id LIMIT 1", Long::class.java)!!

        mvc.get("/api/products/explore") {
            param("ingredient", "${id("아연")},$noRef")
            param("meetsReference", "true")
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
            jsonPath("$.error.details[0].field") { value("meetsReference") }
        }
        mvc.get("/api/products/explore") { param("ingredient", "$noRef") }.andExpect { status { isOk() } }
    }

    @Test
    fun `함량순은 판매 추정, 신제품, 나머지 순이고 그 안에서 함량순이다`() {
        // 최신 실적 연도는 저장된 production_year의 최댓값(2025, setProduction)이다. 규칙은 검색 관련도순과 같다
        val high = product("아연 고함량", reportedOn = LocalDate.of(2015, 1, 1)).also { has(it, "아연", "30") }
        val saleLow = product("아연 판매 A", reportedOn = LocalDate.of(2015, 1, 1)).also { has(it, "아연", "8"); setProduction(it, 100) }
        val saleHigh = product("아연 판매 B", reportedOn = LocalDate.of(2015, 1, 1)).also { has(it, "아연", "12"); setProduction(it, 50) }
        val fresh = product("아연 신제품", reportedOn = LocalDate.of(2025, 3, 1)).also { has(it, "아연", "10") }
        val noIntake = product("아연 원료형", reportedOn = LocalDate.of(2015, 1, 1), intakeMethod = "").also { has(it, "아연", "40"); setProduction(it, 900) }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.items[*].id") {
                value(contains(saleHigh.toInt(), saleLow.toInt(), fresh.toInt(), noIntake.toInt(), high.toInt()))
            }
        }
    }

    @Test
    fun `함량순 판매 추정 단계는 검색과 같은 규칙이다`() {
        // 검색 salesTier(ProductSearchApiTest)와 같은 입력. 최신 실적 연도 = 2025
        val sale = product("아연 판매", reportedOn = LocalDate.of(2015, 1, 1)).also { has(it, "아연", "1"); setProduction(it, 300) }
        // 하반기 첫날 신고·생산 0 → 중립
        val zeroSecondHalf = product("아연 하반기", reportedOn = LocalDate.of(2025, 7, 1)).also { has(it, "아연", "2"); setProduction(it, 0) }
        // 상반기 신고·생산 0 → 판매 추정 아님
        val zeroFirstHalf = product("아연 상반기", reportedOn = LocalDate.of(2025, 6, 30)).also { has(it, "아연", "9"); setProduction(it, 0) }
        // 섭취방법 null·공백은 생산량이 있어도 판매 추정 아님
        val nullIntake = product("아연 원료 A", reportedOn = LocalDate.of(2015, 1, 1), intakeMethod = null).also { has(it, "아연", "8"); setProduction(it, 900) }
        val blankIntake = product("아연 원료 B", reportedOn = LocalDate.of(2015, 1, 1), intakeMethod = "  ").also { has(it, "아연", "7"); setProduction(it, 900) }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.items[*].id") {
                value(contains(sale.toInt(), zeroSecondHalf.toInt(), zeroFirstHalf.toInt(), nullIntake.toInt(), blankIntake.toInt()))
            }
        }
    }

    @Test
    fun `생산실적을 한 번도 받지 않았으면 함량순은 함량만 본다`() {
        // 최신 실적 연도가 없으면(null) 신제품 단계도 없다. 최근 신고 제품이 함량 높은 옛 제품을 앞지르지 않는다
        val old = product("아연 옛", reportedOn = LocalDate.of(2015, 1, 1)).also { has(it, "아연", "30") }
        val recent = product("아연 새", reportedOn = LocalDate.of(2026, 3, 1)).also { has(it, "아연", "5") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(old.toInt(), recent.toInt())) }
        }
    }

    @Test
    fun `최신순에는 판매 추정 단계를 쓰지 않는다`() {
        val sale = product("아연 판매", reportedOn = LocalDate.of(2015, 1, 1)).also { has(it, "아연", "8"); setProduction(it, 100) }
        val newer = product("아연 최근", reportedOn = LocalDate.of(2020, 1, 1)).also { has(it, "아연", "8") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("sort", "latest") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(newer.toInt(), sale.toInt())) }
        }
    }

    @Test
    fun `최신 신고순과 페이지 나누기`() {
        val old = product("A", reportedOn = LocalDate.of(2020, 1, 1)).also { has(it, "아연", "1") }
        val none = product("B", reportedOn = null).also { has(it, "아연", "1") }
        val new = product("C", reportedOn = LocalDate.of(2026, 1, 1)).also { has(it, "아연", "1") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("sort", "latest") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(new.toInt(), old.toInt(), none.toInt())) }
        }
        mvc.get("/api/products/explore") {
            param("ingredient", "${id("아연")}"); param("sort", "latest"); param("size", "2"); param("page", "1")
        }.andExpect {
            jsonPath("$.data.totalCount") { value(3) }
            jsonPath("$.data.items[*].id") { value(contains(none.toInt())) }
        }
    }

    @Test
    fun `잘못된 요청은 400과 필드를 알려준다`() {
        val zinc = id("아연")
        fun expectField(field: String, vararg params: Pair<String, String>) =
            mvc.get("/api/products/explore") { params.forEach { (k, v) -> param(k, v) } }.andExpect {
                status { isBadRequest() }
                jsonPath("$.error.code") { value("INVALID_INPUT") }
                jsonPath("$.error.details[0].field") { value(field) }
                header { string("Cache-Control", containsString("no-store")) } // 오류는 캐시하지 않는다(Spring Security 기본 헤더)
            }

        expectField("ingredient", "ingredient" to "1,2,3,4,5,6")
        expectField("ingredient", "ingredient" to "$zinc,$zinc")
        expectField("ingredient", "ingredient" to "$zinc,")
        expectField("ingredient", "ingredient" to "999999")
        expectField("exclude", "ingredient" to "$zinc", "exclude" to "$zinc")
        expectField("sort", "ingredient" to "$zinc", "sort" to "popular")
        expectField("sort", "ingredient" to "$zinc", "sort" to "amount:${id("철")}")
        expectField("min", "ingredient" to "$zinc", "min" to "5", "max" to "1")
        // 판매 추정은 국내용만이라 수출용만과 함께 쓰면 늘 빈 결과다. "제품 없음"처럼 보이지 않게 거절한다.
        expectField("onSale", "ingredient" to "$zinc", "onSale" to "true", "market" to "export")
        // PostgreSQL numeric을 넘는 값이 DB까지 가 500이 되지 않는다.
        mvc.get("/api/products/explore") { param("ingredient", "$zinc"); param("min", "1e999999999") }.andExpect {
            status { isBadRequest() }
        }
    }

    @Test
    fun `성분 목록 API는 사전 전체와 주 단위를 내려준다`() {
        mvc.get("/api/ingredients").andExpect {
            status { isOk() }
            header { string("Cache-Control", "max-age=60, public") }
            jsonPath("$.data[?(@.name == '엽산')].defaultUnit") { value(contains("mg DFE")) }
            jsonPath("$.data[?(@.name == '아연')].id") { value(contains(id("아연").toInt())) }
            // 기준 충족 필터를 켤 수 있는지 화면이 판단한다. 기준값이 없으면 null.
            jsonPath("$.data[?(@.name == '엽산')].referenceAmount") { value(contains(0.4)) }
            jsonPath("$.data[?(@.name == '엽산')].referenceUnit") { value(contains("mg DFE")) }
            // 화면 표시 단위. 기준치를 mg으로 적는 성분은 null(저장 단위 그대로)
            jsonPath("$.data[?(@.name == '엽산')].displayUnit") { value(contains("μg")) }
            jsonPath("$.data[?(@.name == '아연')].displayUnit") { value(contains(null as Any?)) }
        }
    }

    @Test
    fun `브랜드로 거르고 응답에 브랜드를 붙인다`() {
        val atomy = product("A").also { has(it, "아연", "8"); linkBrand(it, "애터미") }
        val kwangdong = product("B").also { has(it, "아연", "8"); linkBrand(it, "광동제약") }
        product("C").also { has(it, "아연", "8") } // 브랜드 없음
        val brandId = { name: String -> jdbc.queryForObject("SELECT id FROM brand WHERE name = ?", Long::class.java, name)!! }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("brand", "${brandId("애터미")},${brandId("광동제약")}") }.andExpect {
            status { isOk() }
            jsonPath("$.data.totalCount") { value(2) }
            jsonPath("$.data.items[*].id") { value(containsInAnyOrder(atomy.toInt(), kwangdong.toInt())) }
            jsonPath("$.data.items[?(@.id == $atomy)].brand.name") { value(contains("애터미")) }
        }
        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("brand", "999999") }.andExpect {
            status { isBadRequest() }
            jsonPath("$.error.details[0].field") { value("brand") }
        }
    }

    @Test
    fun `수출용 제품은 함량순·최신순 모두 국내 제품 뒤에 온다`() {
        val export = product("아연 골드 <전량수출용>", reportedOn = LocalDate.of(2026, 1, 1)).also { has(it, "아연", "30") }
        val domestic = product("아연 베이직", reportedOn = LocalDate.of(2020, 1, 1)).also { has(it, "아연", "8") }

        for (sort in listOf("amount", "latest")) {
            mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("sort", sort) }.andExpect {
                jsonPath("$.data.items[*].id") { value(contains(domestic.toInt(), export.toInt())) }
            }
        }
    }

    @Test
    fun `market으로 국내용만·수출용만 고르고 응답에 수출용 여부를 붙인다`() {
        val export = product("아연 골드(수출용)").also { has(it, "아연", "30") }
        val domestic = product("아연 베이직").also { has(it, "아연", "8") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("market", "domestic") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(domestic.toInt())) }
            jsonPath("$.data.items[0].exportOnly") { value(false) }
        }
        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("market", "export") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(export.toInt())) }
            jsonPath("$.data.items[0].exportOnly") { value(true) }
        }
    }

    @Test
    fun `onSale=true면 판매 추정 제품(생산실적 0 초과·국내용·섭취방법 있음)만 낸다`() {
        // 메인 인기 성분 카드용. 생산 0, 생산실적 없음, 생산했지만 수출용이거나 섭취방법이 빈(대부분 원료) 제품은 빠진다.
        val onSale = product("아연 베이직").also { has(it, "아연", "8"); setProduction(it, 100) }
        product("아연 단종").also { has(it, "아연", "30"); setProduction(it, 0) }
        product("아연 미상").also { has(it, "아연", "20") }
        product("아연 골드(수출용)").also { has(it, "아연", "15"); setProduction(it, 500) }
        product("아연 분말", intakeMethod = null).also { has(it, "아연", "40"); setProduction(it, 800) }
        product("아연 원료", intakeMethod = " ").also { has(it, "아연", "45"); setProduction(it, 900) }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("onSale", "true") }.andExpect {
            jsonPath("$.data.totalCount") { value(1) }
            jsonPath("$.data.items[*].id") { value(contains(onSale.toInt())) }
        }
        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.totalCount") { value(6) }
        }
    }

    @Test
    fun `onSale=true면 구매 링크가 있는 제품이 판매 추정이 아니어도 나오고 함량과 상관없이 먼저 온다`() {
        // 메인 카드에 구매 버튼이 붙는 제품을 먼저 보여 준다. 링크는 실제 판매처를 확인해 넣은 것이라 판매 추정보다 강한 근거다.
        val estimated = product("아연 골드").also { has(it, "아연", "30"); setProduction(it, 100) }
        val linkedLow = product("아연 라이트").also { has(it, "아연", "5"); setProduction(it, 100); link(it) }
        val linkedNoProduction = product("아연 신상").also { has(it, "아연", "10"); link(it) }
        product("아연 수출(수출용)").also { has(it, "아연", "40"); setProduction(it, 100); link(it) }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("onSale", "true") }.andExpect {
            jsonPath("$.data.totalCount") { value(3) }
            // 메인 카드는 링크 있는 제품 안에서 함량순 그대로다. 판매 추정 단계를 쓰지 않는다(링크가 판매 추정보다 강한 근거, 2026-11-30 리뷰)
            jsonPath("$.data.items[*].id") { value(contains(linkedNoProduction.toInt(), linkedLow.toInt(), estimated.toInt())) }
        }
        // onSale이 아니면 링크로 순서를 바꾸지 않는다(판매 추정 단계 → 함량순).
        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("market", "domestic") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(estimated.toInt(), linkedLow.toInt(), linkedNoProduction.toInt())) }
        }
    }

    @Test
    fun `onSale=true에서 링크 개수는 순서에 영향이 없고 검색 링크만 있는 제품은 판매 근거로 보지 않는다`() {
        val one = product("아연 골드").also { has(it, "아연", "30"); link(it) }
        val two = product("아연 라이트").also { has(it, "아연", "5"); link(it); link(it, "SEARCH") }
        product("아연 검색만").also { has(it, "아연", "50"); link(it, "SEARCH") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("onSale", "true") }.andExpect {
            jsonPath("$.data.totalCount") { value(2) }
            jsonPath("$.data.items[*].id") { value(contains(one.toInt(), two.toInt())) }
        }
    }

    @Test
    fun `제품 이미지 URL을 붙인다`() {
        product("아연 골드").also { has(it, "아연", "30"); setImage(it, "https://image.example.com/a.jpg") }

        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.items[0].imageUrl") { value("https://image.example.com/a.jpg") }
        }
    }

    @Test
    fun `카테고리만 고르면 그 기능성 제품 전체를 최신순으로 내고 성분 열은 비어 있다`() {
        val old = product("A", reportedOn = LocalDate.of(2020, 1, 1), functionalMaterials = "루테인(고시형)").also { categorize(it, "EYE") }
        val new = product("B", reportedOn = LocalDate.of(2026, 1, 1)).also { categorize(it, "EYE", "FATIGUE") }
        product("C").also { categorize(it, "LIVER") }
        product("D") // 카테고리 없음

        mvc.get("/api/products/explore") { param("category", "EYE") }.andExpect {
            status { isOk() }
            jsonPath("$.data.totalCount") { value(2) }
            jsonPath("$.data.items[*].id") { value(contains(new.toInt(), old.toInt())) }
            jsonPath("$.data.ingredients") { isEmpty() }
            jsonPath("$.data.baseIngredientId") { value(null as Any?) }
            jsonPath("$.data.items[0].amounts") { isEmpty() }
            // 성분을 모르는 사용자가 어떤 원료인지 보도록 기능성 원료 원문과 카테고리를 붙인다.
            jsonPath("$.data.items[0].categories[*].code") { value(contains("EYE", "FATIGUE")) }
            jsonPath("$.data.items[1].functionalMaterials") { value("루테인(고시형)") }
        }
    }

    @Test
    fun `카테고리와 성분을 함께 고르면 둘 다 맞는 제품을 함량순으로 낸다`() {
        val high = product("A").also { has(it, "아연", "10"); categorize(it, "EYE") }
        val low = product("B").also { has(it, "아연", "5"); categorize(it, "EYE") }
        product("C").also { has(it, "아연", "20") } // 눈 아님
        product("D").also { categorize(it, "EYE") } // 아연 없음

        mvc.get("/api/products/explore") { param("category", "EYE"); param("ingredient", "${id("아연")}") }.andExpect {
            jsonPath("$.data.items[*].id") { value(contains(high.toInt(), low.toInt())) }
            jsonPath("$.data.baseIngredientId") { value(id("아연").toInt()) }
        }
    }

    @Test
    fun `성분 없이는 함량 조건을 쓸 수 없고 성분과 카테고리가 모두 없으면 400이다`() {
        fun expectField(field: String, vararg params: Pair<String, String>) =
            mvc.get("/api/products/explore") { params.forEach { (k, v) -> param(k, v) } }.andExpect {
                status { isBadRequest() }
                jsonPath("$.error.details[0].field") { value(field) }
            }

        expectField("ingredient")
        expectField("category", "category" to "NOSE")
        expectField("category", "category" to "eye")
        expectField("sort", "category" to "EYE", "sort" to "amount")
        expectField("min", "category" to "EYE", "min" to "1")
        expectField("meetsReference", "category" to "EYE", "meetsReference" to "true")
    }

    @Test
    fun `빈 sort와 빈 category는 고르지 않은 것으로 본다`() {
        val high = product("A").also { has(it, "아연", "10") }
        val low = product("B", reportedOn = LocalDate.of(2026, 1, 1)).also { has(it, "아연", "5") }

        // sort= 는 예전처럼 기본값(성분이 있으면 함량순)이다.
        mvc.get("/api/products/explore") { param("ingredient", "${id("아연")}"); param("sort", ""); param("category", "") }.andExpect {
            status { isOk() }
            jsonPath("$.data.items[*].id") { value(contains(high.toInt(), low.toInt())) }
        }
        mvc.get("/api/products/explore") { param("category", "") }.andExpect {
            status { isBadRequest() }
            jsonPath("$.error.details[0].field") { value("ingredient") }
        }
    }

    @Test
    fun `카테고리 목록 API는 판정 순서대로 공개 제품 수와 함께 내려준다`() {
        product("A").also { categorize(it, "EYE") }
        product("B").also { categorize(it, "EYE", "LIVER") }
        product("C", rawMaterial = true).also { categorize(it, "EYE") }
        product("D", status = "DELETED").also { categorize(it, "EYE") }

        mvc.get("/api/categories").andExpect {
            status { isOk() }
            header { string("Cache-Control", "max-age=60, public") }
            jsonPath("$.data[0].code") { value("EYE") }
            jsonPath("$.data[0].label") { value("눈") }
            jsonPath("$.data[0].productCount") { value(2) }
            jsonPath("$.data[1].code") { value("LIVER") }
            jsonPath("$.data[1].productCount") { value(1) }
            // 제품이 없는 카테고리도 빠지지 않는다(화면의 카테고리 칩이 데이터에 따라 바뀌지 않게).
            jsonPath("$.data[?(@.code == 'HAIR')].productCount") { value(contains(0)) }
        }
    }

    private fun categorize(productId: Long, vararg categories: String) {
        categories.forEach { jdbc.update("INSERT INTO product_category (product_id, category) VALUES (?, ?)", productId, it) }
    }

    private fun id(name: String): Long = jdbc.queryForObject("SELECT id FROM ingredient WHERE name = ?", Long::class.java, name)!!

    private fun linkBrand(productId: Long, brandName: String) {
        jdbc.update("UPDATE product SET brand_id = (SELECT id FROM brand WHERE name = ?) WHERE id = ?", brandName, productId)
    }

    private fun setProduction(productId: Long, qty: Long) {
        jdbc.update("UPDATE product SET production_year = 2025, production_qty = ? WHERE id = ?", qty, productId)
    }

    private fun link(productId: Long, type: String = "DETAIL") {
        jdbc.update(
            "INSERT INTO shopping_link (product_id, store, type, url, checked_at) VALUES (?, 'NAVER', ?, ?, now())",
            productId, type, "https://naver.me/p$productId-$type",
        )
    }

    private fun setImage(productId: Long, url: String) {
        jdbc.update("UPDATE product SET image_url = ? WHERE id = ?", url, productId)
    }

    private fun product(
        name: String,
        form: String? = null,
        reportedOn: LocalDate? = null,
        rawMaterial: Boolean = false,
        status: String = "ACTIVE",
        functionalMaterials: String? = null,
        intakeMethod: String? = "1일 1회, 1회 1정",
    ): Long = jdbc.queryForObject(
        """
        INSERT INTO product (report_no, name, raw_material, status, parse_status, parser_version, reported_on, form, export_only, functional_materials, intake_method)
        VALUES (?, ?, ?, ?, 'PARSED', '1', ?, ?, ?, ?, ?) RETURNING id
        """,
        Long::class.java,
        "R${seq++}", name, rawMaterial, status, reportedOn, form, ExportName.isExportOnly(name), functionalMaterials, intakeMethod,
    )!!

    private fun has(productId: Long, ingredientName: String, dailyAmount: String?, unit: String = "mg") {
        jdbc.update(
            """
            INSERT INTO product_ingredient (product_id, ingredient_id, raw_name, amount, unit, basis_amount, basis_unit,
                                            extraction_method, parser_version, daily_amount, daily_unit)
            VALUES (?, (SELECT id FROM ingredient WHERE name = ?), ?, 1, 'mg', 1, '일', 'RULE', '1', ?, ?)
            """,
            productId, ingredientName, ingredientName, dailyAmount?.let(::BigDecimal), dailyAmount?.let { unit },
        )
    }
}
