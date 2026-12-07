package com.alkkuni.api.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// 가이드(4.4)에 실제 예제 값(키·암호문·서명 쌍)이 없어, 가이드의 Java 예제(암호화·서명 쪽)를 그대로 옮긴 NaverNotice로 만든 값을 연다.
class NaverUnlinkNoticeTest {
    private val now = Instant.parse("2026-12-07T03:00:00Z")
    private val notice = NaverUnlinkNotice(CLIENT_ID, CLIENT_SECRET, Clock.fixed(now, ZoneOffset.UTC))

    @Test
    fun `가이드 규격으로 암호화·서명한 알림은 이용자 식별자를 돌려준다`() {
        val sent = NaverNotice.of("abcdefgABCDEFG1234567", now.epochSecond)
        assertEquals("abcdefgABCDEFG1234567", notice.open(CLIENT_ID, sent.encryptUniqueId, sent.timestamp, sent.signature))
    }

    @Test
    fun `서명 패딩이 붙어 와도 같은 서명으로 본다`() {
        val sent = NaverNotice.of("id-1", now.epochSecond)
        assertEquals("id-1", notice.open(CLIENT_ID, sent.encryptUniqueId, sent.timestamp, sent.signature + "="))
    }

    @Test
    fun `서명·암호문·clientId 중 하나라도 다르면 거부한다`() {
        val sent = NaverNotice.of("id-1", now.epochSecond)
        val other = NaverNotice.of("id-2", now.epochSecond)
        assertNull(notice.open(CLIENT_ID, sent.encryptUniqueId, sent.timestamp, other.signature))
        assertNull(notice.open(CLIENT_ID, other.encryptUniqueId, sent.timestamp, sent.signature))
        assertNull(notice.open("other-client", sent.encryptUniqueId, sent.timestamp, sent.signature))
        assertNull(notice.open(CLIENT_ID, sent.encryptUniqueId, sent.timestamp, "not base64!"))
        // 다른 시크릿으로 만든 알림(서명 키가 다르다)
        val forged = NaverNotice.of("id-1", now.epochSecond, secret = "other-secret")
        assertNull(notice.open(CLIENT_ID, forged.encryptUniqueId, forged.timestamp, forged.signature))
    }

    @Test
    fun `timestamp가 앞뒤 5분을 넘으면 거부한다`() {
        val limit = NaverUnlinkNotice.MAX_SKEW.seconds
        listOf(now.epochSecond - limit, now.epochSecond + limit).forEach {
            val sent = NaverNotice.of("id-1", it)
            assertEquals("id-1", notice.open(CLIENT_ID, sent.encryptUniqueId, sent.timestamp, sent.signature))
        }
        listOf(now.epochSecond - limit - 1, now.epochSecond + limit + 1).forEach {
            val sent = NaverNotice.of("id-1", it)
            assertNull(notice.open(CLIENT_ID, sent.encryptUniqueId, sent.timestamp, sent.signature))
        }
        assertNull(notice.open(CLIENT_ID, "x", "not-a-number", "y"))
    }

    companion object {
        // application-test.yaml의 네이버 더미 값
        const val CLIENT_ID = "test-naver"
        const val CLIENT_SECRET = "test-naver-secret"
    }
}

// 네이버가 보내는 알림을 가이드 4.4.2·4.4.3 Java 예제대로 만든다(generateKey·doEncryptWithPkcs5·generateMac).
data class NaverNotice(val encryptUniqueId: String, val timestamp: String, val signature: String) {
    companion object {
        fun of(uniqueId: String, epochSecond: Long, secret: String = NaverUnlinkNoticeTest.CLIENT_SECRET): NaverNotice {
            val key = MessageDigest.getInstance("MD5").digest(secret.toByteArray()).copyOfRange(0, 16)
            val iv = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv)) }
            val encrypted = Base64.getUrlEncoder().withoutPadding().encodeToString(iv + cipher.doFinal(uniqueId.toByteArray()))
            val timestamp = epochSecond.toString()
            val base = String.format("clientId=%s&encryptUniqueId=%s&timestamp=%s", NaverUnlinkNoticeTest.CLIENT_ID, encrypted, timestamp)
            val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(base.toByteArray())
            return NaverNotice(encrypted, timestamp, Base64.getUrlEncoder().withoutPadding().encodeToString(mac))
        }
    }
}
