package com.alkkuni.batch.recall

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import com.alkkuni.core.recall.repository.RecallRepository
import kotlin.concurrent.thread
import org.springframework.test.context.ActiveProfiles
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// 규칙: PLANNING.md "회수 매칭·알림". 이름이 아무리 같아도 자동으로 연결하지 않는다.
@SpringBootTest(
    properties = [
        "spring.flyway.locations=filesystem:../api/src/main/resources/db/migration",
        "foodsafety.api-key=test-key",
    ],
)
@Testcontainers
@ActiveProfiles("test")
class RecallMatcherTest(
    @Autowired private val matcher: RecallMatcher,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val recallRepository: RecallRepository,
    @Autowired private val tx: TransactionTemplate,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")

        private const val HEALTH = "건강기능식품"
    }

    /** 테스트에서 시각을 정하는 시계. 앱의 시계(BatchConfig)보다 먼저 주입된다. */
    class MutableClock : Clock() {
        private val zone: ZoneId = ZoneId.of("Asia/Seoul")
        private var instant: Instant = Instant.now()
        // 읽을 때마다 이만큼 흐른다. 작업 도중 시간이 지나는 것을 흉내 낸다
        var tick: Duration = Duration.ZERO

        fun set(time: LocalDateTime) {
            instant = time.atZone(zone).toInstant()
            tick = Duration.ZERO
        }

        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = instant.also { instant = instant.plus(tick) }
    }

    @TestConfiguration
    class ClockConfig {
        @Bean
        @Primary
        fun mutableClock() = MutableClock()
    }

    private val at = LocalDateTime.of(2026, 12, 12, 4, 30)

    @Autowired private lateinit var clock: MutableClock

    // 매칭은 시계를 읽어 연결 시각을 찍는다. 테스트는 시각을 정해 두고 돌린다
    private fun matchAt(time: LocalDateTime) = clock.set(time).let { matcher.match() }
    private var seq = 0

    @BeforeEach
    fun clean() {
        jdbc.execute("TRUNCATE recall, recall_match_candidate, notification, product, product_ingredient, product_category, shopping_link, drawer_item")
    }

    @Test
    fun `신고번호가 같은 건강기능식품 회수는 자동으로 연결한다`() {
        val product = product("2004001", "메타그린 슬림업")
        val recall = recall("2004001", "메타그린 슬림업(30정)")

        val result = matchAt(at)

        assertEquals(Match(product, "AUTO_MATCHED", at), matchOf(recall))
        assertEquals(emptyList(), candidates(recall))
        assertEquals(1, result.autoMatched)
    }

    @Test
    fun `연결 시각은 작업을 시작한 때가 아니라 일을 마친 뒤에 찍는다`() {
        // 작업 시작 시각을 찍으면, 그 뒤 커밋 전까지 서랍에 담은 회원이 발송 대상(created_at <= matched_at)에서 빠진다
        product("2004001", "메타그린 슬림업")
        val auto = recall("2004001", "메타그린 슬림업")
        product("1", "멀티비타민 올인원")
        val pending = recall(null, "멀티비타민 올인원")
        clock.set(at)
        clock.tick = Duration.ofMinutes(1)

        matcher.match()

        val startedAt = jdbc.queryForObject("SELECT created_at FROM recall_match_candidate WHERE recall_id = ?", LocalDateTime::class.java, pending)!!
        assertTrue(matchOf(auto).matchedAt!! > startedAt, "${matchOf(auto).matchedAt} > $startedAt")
    }

    @Test
    fun `건강기능식품이 아닌 회수는 번호가 같아도 매칭하지 않는다`() {
        product("2004001", "슬림 음료")
        val recall = recall("2004001", "슬림 음료", type = "가공식품")

        matchAt(at)

        assertEquals(Match(null, null, null), matchOf(recall))
        assertEquals(emptyList(), candidates(recall))
    }

    @Test
    fun `번호가 없으면 이름이 똑같아도 연결하지 않고 후보로 둔다`() {
        // 같은 이름이 여러 회사에 있다(로컬 측정 2026-12-09, 유사도 1.00)
        val a = product("1", "멀티비타민 올인원")
        val b = product("2", "멀티비타민 올인원")
        val recall = recall(null, "멀티비타민 올인원")

        val result = matchAt(at)

        assertEquals(Match(null, "PENDING_REVIEW", null), matchOf(recall))
        assertEquals(setOf(a, b), candidates(recall).map { it.productId }.toSet())
        assertTrue(candidates(recall).all { it.score == "1.000" && it.status == "PENDING" })
        assertEquals(1, result.pendingReview)
    }

    @Test
    fun `번호는 있는데 그 제품이 없으면 이름으로 후보를 찾는다`() {
        val similar = product("1", "알티지 오메가3 1100 프리미엄")
        val recall = recall("9999", "프리미엄 알티지 오메가-3 1100")

        matchAt(at)

        assertEquals("PENDING_REVIEW", matchOf(recall).status)
        assertEquals(listOf(similar), candidates(recall).map { it.productId })
    }

    @Test
    fun `유사도 0_4 미만은 후보가 아니고 후보가 없으면 NO_MATCH다`() {
        // 유사도 0.39. `%`(기본 0.3)는 통과하지만 0.4에서 걸러진다
        product("1", "알티지 오메가3 1100 프리미엄 플러스")
        product("2", "홍삼정 골드")
        val recall = recall(null, "알티지 오메가3")

        val result = matchAt(at)

        assertEquals(Match(null, "NO_MATCH", null), matchOf(recall))
        assertEquals(emptyList(), candidates(recall))
        assertEquals(1, result.noMatch)
    }

    @Test
    fun `후보는 유사도 순 상위 5개이고 같으면 제조사가 비슷한 제품이 앞선다`() {
        val names = listOf("루테인 지아잔틴 골드", "루테인 지아잔틴", "루테인 지아잔틴 플러스", "루테인 지아잔틴 164", "루테인 지아잔틴 아이", "루테인 지아잔틴 맥스")
        val ids = names.mapIndexed { i, n -> product("$i", n) }
        // "루테인 지아잔틴"과 이름이 같은 제품을 하나 더 둔다. 제조사가 회수 업체와 비슷하면 그쪽이 먼저다
        val sameMaker = product("x", "루테인 지아잔틴", manufacturer = "(주)알꾼헬스")
        val recall = recall(null, "루테인 지아잔틴", manufacturer = "알꾼헬스")

        matchAt(at)

        val found = candidates(recall)
        assertEquals(5, found.size)
        assertEquals(listOf(sameMaker, ids[1]), found.take(2).map { it.productId })
        assertTrue(found.zipWithNext().all { (x, y) -> x.score >= y.score })
    }

    @Test
    fun `목록에서 빠진 회수도 매칭한다`() {
        val product = product("2004001", "메타그린 슬림업")
        val recall = recall("2004001", "메타그린 슬림업", listStatus = "DELISTED")

        matchAt(at)

        assertEquals(product, matchOf(recall).productId)
    }

    @Test
    fun `다시 돌리면 검수 대기와 후보 없음만 다시 맞추고 이미 연결된 건은 그대로 둔다`() {
        val matched = product("2004001", "메타그린 슬림업")
        val auto = recall("2004001", "메타그린 슬림업")
        val pending = recall(null, "멀티비타민 올인원")
        product("1", "멀티비타민 올인원")
        val noMatch = recall("2004999", "아쿠아셀 오메가3")
        matchAt(at)

        // 그사이 번호가 맞는 제품과 이름이 비슷한 제품이 적재됐다
        val loaded = product("2004999", "아쿠아셀 알티지 오메가3")
        val newCandidate = product("2", "멀티비타민 올인원 플러스")
        val later = at.plusDays(1)
        val result = matchAt(later)

        assertEquals(Match(matched, "AUTO_MATCHED", at), matchOf(auto))
        assertEquals(Match(loaded, "AUTO_MATCHED", later), matchOf(noMatch))
        assertEquals("PENDING_REVIEW", matchOf(pending).status)
        // 이미 있던 후보는 중복으로 생기지 않고 새 후보만 늘어난다
        assertEquals(2, candidates(pending).size)
        assertTrue(newCandidate in candidates(pending).map { it.productId })
        assertEquals(1, result.autoMatched)
    }

    @Test
    fun `거절한 후보만 남은 회수는 다시 돌려도 되살아나지 않고 NO_MATCH다`() {
        product("1", "멀티비타민 올인원")
        val recall = recall(null, "멀티비타민 올인원")
        matchAt(at)
        jdbc.update("UPDATE recall_match_candidate SET status = 'REJECTED' WHERE recall_id = ?", recall)

        matchAt(at.plusDays(1))

        assertEquals("NO_MATCH", matchOf(recall).status)
        assertEquals(listOf("REJECTED"), candidates(recall).map { it.status })
    }

    @Test
    fun `상위 후보를 모두 거절하면 다음 실행에서 그다음 후보가 올라온다`() {
        val names = listOf("루테인 지아잔틴", "루테인 지아잔틴 골드", "루테인 지아잔틴 플러스", "루테인 지아잔틴 164", "루테인 지아잔틴 아이", "루테인 지아잔틴 맥스")
        val ids = names.mapIndexed { i, n -> product("$i", n) }
        val recall = recall(null, "루테인 지아잔틴")
        matchAt(at)
        val first = candidates(recall).map { it.productId }
        assertEquals(5, first.size)
        jdbc.update("UPDATE recall_match_candidate SET status = 'REJECTED' WHERE recall_id = ?", recall)

        matchAt(at.plusDays(1))

        // 거절한 후보가 상위 5개 자리를 차지하지 않는다
        val sixth = ids.single { it !in first }
        assertEquals(listOf(sixth), candidates(recall).filter { it.status == "PENDING" }.map { it.productId })
        assertEquals("PENDING_REVIEW", matchOf(recall).status)
    }

    @Test
    fun `검수 대기였던 회수가 번호로 연결되면 남은 대기 후보를 지운다`() {
        product("1", "멀티비타민 올인원")
        val recall = recall("2004999", "멀티비타민 올인원")
        matchAt(at)
        assertEquals(1, candidates(recall).size)

        val loaded = product("2004999", "멀티비타민 올인원 골드")
        matchAt(at.plusDays(1))

        // 남겨 두면 검수 목록에 떠서, 수락하면 자동 연결을 덮는다
        assertEquals(Match(loaded, "AUTO_MATCHED", at.plusDays(1)), matchOf(recall))
        assertEquals(emptyList(), candidates(recall))
    }

    @Test
    fun `사람이 확정한 회수는 다시 맞추지 않는다`() {
        val confirmed = product("1", "멀티비타민 올인원")
        val other = product("2004001", "다른 제품")
        val recall = recall("2004001", "멀티비타민 올인원")
        jdbc.update("UPDATE recall SET product_id = ?, match_status = 'CONFIRMED', matched_at = ? WHERE id = ?", confirmed, at, recall)

        matchAt(at.plusDays(1))

        assertEquals(Match(confirmed, "CONFIRMED", at), matchOf(recall))
        assertTrue(other != matchOf(recall).productId)
    }

    @Test
    fun `거절된 짝은 신고번호가 같아도 자동 연결하지 않고 후보 검수로 보낸다`() {
        // 관리자가 연결을 해제하면 그 짝을 REJECTED로 남긴다(PR ④). 번호가 그대로면 다음 새벽에 다시 붙으면 안 된다
        val rejected = product("2004001", "메타그린 슬림업")
        val recall = recall("2004001", "메타그린 슬림업")
        jdbc.update(
            "INSERT INTO recall_match_candidate (recall_id, product_id, score, status, created_at) VALUES (?, ?, 1.000, 'REJECTED', ?)",
            recall, rejected, at,
        )

        val result = matchAt(at)

        assertEquals(Match(null, "NO_MATCH", null), matchOf(recall))
        assertEquals(listOf(Candidate(rejected, "1.000", "REJECTED")), candidates(recall))
        assertEquals(0, result.autoMatched)
    }

    @Test
    fun `수집이 회수를 읽은 사이 관리자가 확정해도 수집 저장이 연결을 덮어쓰지 않는다`() {
        // 04:30 수집(RecallSnapshotApplier)은 회수를 잠그지 않고 읽어 매일 seen()으로 고친다(PR #95 리뷰).
        // 모든 칼럼을 UPDATE하면 그사이 관리자가 확정한 product_id·match_status·matched_at을 옛 값으로 되돌린다
        val confirmed = product("1", "멀티비타민 올인원")
        val recall = recall(null, "멀티비타민 올인원")
        jdbc.update("UPDATE recall SET match_status = 'PENDING_REVIEW' WHERE id = ?", recall)

        tx.executeWithoutResult {
            val loaded = recallRepository.findById(recall).orElseThrow()
            // 다른 연결(관리자 수락)이 먼저 커밋한다
            thread {
                jdbc.update("UPDATE recall SET product_id = ?, match_status = 'CONFIRMED', matched_at = ? WHERE id = ?", confirmed, at, recall)
            }.join()
            loaded.seen(null, "멀티비타민 올인원", null, HEALTH, null, null, null, null, at.plusHours(1))
        }

        assertEquals(Match(confirmed, "CONFIRMED", at), matchOf(recall))
    }

    data class Match(val productId: Long?, val status: String?, val matchedAt: LocalDateTime?)
    data class Candidate(val productId: Long, val score: String, val status: String)

    private fun matchOf(recallId: Long): Match = jdbc.queryForObject(
        "SELECT product_id, match_status, matched_at FROM recall WHERE id = ?",
        { rs, _ -> Match(rs.getObject(1) as Long?, rs.getString(2), rs.getObject(3, LocalDateTime::class.java)) },
        recallId,
    )!!

    private fun candidates(recallId: Long): List<Candidate> = jdbc.query(
        "SELECT product_id, score, status FROM recall_match_candidate WHERE recall_id = ? ORDER BY id",
        { rs, _ -> Candidate(rs.getLong(1), rs.getBigDecimal(2).toPlainString(), rs.getString(3)) },
        recallId,
    )

    private fun product(reportNo: String, name: String, manufacturer: String? = null): Long = jdbc.queryForObject(
        """
        INSERT INTO product (report_no, name, manufacturer, raw_material, parse_status, parser_version, status)
        VALUES (?, ?, ?, false, 'NO_AMOUNT', 'test', 'ACTIVE') RETURNING id
        """.trimIndent(),
        Long::class.java, reportNo, name, manufacturer,
    )!!

    private fun recall(
        reportNo: String?,
        productName: String,
        type: String = HEALTH,
        manufacturer: String? = null,
        listStatus: String = "LISTED",
    ): Long = jdbc.queryForObject(
        """
        INSERT INTO recall (source_seq, report_no, product_name, manufacturer, product_type, list_status, first_seen_at, last_seen_at)
        VALUES (?, ?, ?, ?, ?, ?, now(), now()) RETURNING id
        """.trimIndent(),
        Long::class.java, "S${seq++}", reportNo, productName, manufacturer, type, listStatus,
    )!!
}
