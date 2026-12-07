package com.alkkuni.api.drawer

import com.alkkuni.api.auth.MemberLoginService
import com.alkkuni.api.auth.MemberOAuth2UserService
import com.alkkuni.api.auth.SocialProfile
import com.alkkuni.core.member.enums.AuthProvider
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.math.BigDecimal
import kotlin.test.assertEquals

// 서랍 담기·빼기·목록을 실제 DB로 확인한다.
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class DrawerApiTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val loginService: MemberLoginService,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    private var seq = 0

    @BeforeEach
    fun clean() {
        jdbc.update("DELETE FROM member") // drawer_item은 ON DELETE CASCADE
        jdbc.update("DELETE FROM product_ingredient")
        jdbc.update("DELETE FROM product")
    }

    @Test
    fun `비로그인은 목록·담기 모두 401 JSON이다`() {
        val id = product("루테인")
        mvc.get("/api/drawer").andExpect {
            status { isUnauthorized() }
            jsonPath("$.error.code") { value("UNAUTHORIZED") }
        }
        mvc.put("/api/drawer/items/$id") { with(csrf()) }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `CSRF 토큰 없는 담기는 403이고 담기지 않는다`() {
        val user = login("a")
        val id = product("루테인")
        mvc.put("/api/drawer/items/$id") { with(user) }.andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
        }
        assertEquals(0, count())
    }

    @Test
    fun `담기와 빼기는 여러 번 해도 결과가 같고 목록은 최근 담은 것부터 캐시 없이 준다`() {
        val user = login("a")
        val first = product("루테인")
        val second = product("비타민D", imageUrl = "https://shop-phinf.pstatic.net/a.jpg", productionQty = 1200)

        mvc.put("/api/drawer/items/$first") { with(user); with(csrf()) }.andExpect { status { isNoContent() } }
        mvc.put("/api/drawer/items/$second") { with(user); with(csrf()) }.andExpect { status { isNoContent() } }
        mvc.put("/api/drawer/items/$second") { with(user); with(csrf()) }.andExpect { status { isNoContent() } }
        assertEquals(2, count())

        mvc.get("/api/drawer") { with(user) }.andExpect {
            status { isOk() }
            header { string("Cache-Control", "no-store") }
            jsonPath("$.data.limit") { value(DrawerService.LIMIT) }
            jsonPath("$.data.items.length()") { value(2) }
            jsonPath("$.data.items[0].productId") { value(second) }
            jsonPath("$.data.items[0].imageUrl") { value("https://shop-phinf.pstatic.net/a.jpg") }
            jsonPath("$.data.items[0].recentlyProduced") { value(true) }
            jsonPath("$.data.items[1].productId") { value(first) }
            jsonPath("$.data.items[1].recentlyProduced") { value(false) }
            jsonPath("$.data.items[1].delisted") { value(false) }
        }

        mvc.delete("/api/drawer/items/$first") { with(user); with(csrf()) }.andExpect { status { isNoContent() } }
        mvc.delete("/api/drawer/items/$first") { with(user); with(csrf()) }.andExpect { status { isNoContent() } }
        assertEquals(1, count())
    }

    @Test
    fun `다른 회원의 서랍은 보이지도 지워지지도 않는다`() {
        val a = login("a")
        val b = login("b")
        val id = product("루테인")
        mvc.put("/api/drawer/items/$id") { with(a); with(csrf()) }

        mvc.get("/api/drawer") { with(b) }.andExpect { jsonPath("$.data.items.length()") { value(0) } }
        mvc.delete("/api/drawer/items/$id") { with(b); with(csrf()) }.andExpect { status { isNoContent() } }
        mvc.get("/api/drawer") { with(a) }.andExpect { jsonPath("$.data.items.length()") { value(1) } }
    }

    @Test
    fun `한도를 넘으면 409이고 이미 담긴 제품은 다시 담아도 성공이다`() {
        val user = login("a")
        val ids = (1..DrawerService.LIMIT).map { product("제품$it") }
        ids.forEach { mvc.put("/api/drawer/items/$it") { with(user); with(csrf()) } }

        mvc.put("/api/drawer/items/${product("하나 더")}") { with(user); with(csrf()) }.andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("DRAWER_FULL") }
        }
        mvc.put("/api/drawer/items/${ids.first()}") { with(user); with(csrf()) }.andExpect { status { isNoContent() } }
        assertEquals(DrawerService.LIMIT, count())
    }

    @Test
    fun `없거나 식약처 목록에서 빠진 제품은 새로 담지 않지만 이미 담긴 것은 목록에 표시와 함께 남는다`() {
        val user = login("a")
        val kept = product("루테인")
        mvc.put("/api/drawer/items/$kept") { with(user); with(csrf()) }
        jdbc.update("UPDATE product SET status = 'DELETED' WHERE id = ?", kept)

        mvc.put("/api/drawer/items/${product("빠진 제품", status = "DELETED")}") { with(user); with(csrf()) }.andExpect {
            status { isNotFound() }
            jsonPath("$.error.code") { value("PRODUCT_NOT_FOUND") }
        }
        mvc.put("/api/drawer/items/999999") { with(user); with(csrf()) }.andExpect { status { isNotFound() } }

        mvc.get("/api/drawer") { with(user) }.andExpect {
            jsonPath("$.data.items.length()") { value(1) }
            jsonPath("$.data.items[0].delisted") { value(true) }
        }
    }

    @Test
    fun `카드 둘째 줄은 성분표 첫 성분과 서로 다른 성분 수다`() {
        val user = login("a")
        // 아연(V11): 상한 35mg, 2배 70mg 초과면 오류 의심
        val plain = product("멀티팩", basisCheck = "UNREADABLE")
        ingredient(plain, "비타민 D", "0.01")
        ingredient(plain, null, "3", rawName = "미확인성분X")
        ingredient(plain, "비타민 D", "0.01") // 같은 성분 행이 또 있어도(멀티팩) 한 종으로 센다
        val suspect = product("오류 의심")
        ingredient(suspect, "아연", "100")
        ingredient(suspect, "비타민 D", "0.01")
        val review = product("검수 대기", parseStatus = "NEEDS_REVIEW")
        ingredient(review, "아연", "8.5")
        val empty = product("성분 없음")
        listOf(empty, review, suspect, plain).forEach { mvc.put("/api/drawer/items/$it") { with(user); with(csrf()) } }

        mvc.get("/api/drawer") { with(user) }.andExpect {
            jsonPath("$.data.items[0].mainIngredient.name") { value("비타민 D") }
            jsonPath("$.data.items[0].mainIngredient.dailyAmount") { value(0.01) }
            jsonPath("$.data.items[0].mainIngredient.dailyUnit") { value("mg") }
            jsonPath("$.data.items[0].mainIngredient.displayUnit") { value("μg") }
            jsonPath("$.data.items[0].ingredientCount") { value(2) }
            // 하루치인지 확인 못 한 값은 숨기지 않고 화면이 "표시 기준량"을 붙이게 함께 준다
            jsonPath("$.data.items[0].basisCheck") { value("UNREADABLE") }
            // 틀릴 수 있는 함량은 경고 없이 카드에 싣지 않고 이름만 준다
            jsonPath("$.data.items[1].mainIngredient.name") { value("아연") }
            jsonPath("$.data.items[1].mainIngredient.dailyAmount") { value(null as Any?) }
            jsonPath("$.data.items[1].ingredientCount") { value(2) }
            jsonPath("$.data.items[2].mainIngredient.dailyAmount") { value(null as Any?) }
            jsonPath("$.data.items[3].mainIngredient") { value(null as Any?) }
            jsonPath("$.data.items[3].ingredientCount") { value(0) }
        }
    }

    @Test
    fun `세션은 남았는데 회원이 지워졌으면 목록·담기 모두 401이다`() {
        val id = product("루테인")
        val gone = oauth2Login().oauth2User(principal(999_999))
        mvc.put("/api/drawer/items/$id") { with(gone); with(csrf()) }.andExpect { status { isUnauthorized() } }
        mvc.get("/api/drawer") { with(gone) }.andExpect { status { isUnauthorized() } }
    }

    private fun login(providerUserId: String) =
        oauth2Login().oauth2User(principal(loginService.login(SocialProfile(AuthProvider.KAKAO, providerUserId, null, false, null)).id!!))

    private fun principal(memberId: Long) = DefaultOAuth2User(
        listOf(SimpleGrantedAuthority("ROLE_USER")),
        mapOf(MemberOAuth2UserService.MEMBER_ID to memberId.toString()),
        MemberOAuth2UserService.MEMBER_ID,
    )

    private fun product(
        name: String,
        status: String = "ACTIVE",
        imageUrl: String? = null,
        productionQty: Long? = null,
        parseStatus: String = "PARSED",
        basisCheck: String? = null,
    ): Long =
        jdbc.queryForObject(
            """
            INSERT INTO product (report_no, name, raw_material, status, parse_status, parser_version, export_only, image_url, production_qty, basis_check)
            VALUES (?, ?, false, ?, ?, '1', false, ?, ?, ?) RETURNING id
            """,
            Long::class.java,
            "D${seq++}", name, status, parseStatus, imageUrl, productionQty, basisCheck,
        )!!

    // 사전(ingredient)에 있는 이름이면 연결하고, null이면 원문 이름만 둔다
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

    private fun count(): Int = jdbc.queryForObject("SELECT count(*) FROM drawer_item", Int::class.java)!!
}
