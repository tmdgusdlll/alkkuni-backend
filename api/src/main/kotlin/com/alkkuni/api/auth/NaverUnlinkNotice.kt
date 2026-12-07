package com.alkkuni.api.auth

import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * 네이버 연결 끊기 알림(네이버 로그인 개발 가이드 4.4) 검증과 복호화.
 * - 키(4.4.2·4.4.3 같음): md5(CLIENT_SECRET)의 앞 16바이트(MD5 결과가 16바이트라 그대로다)
 * - signature: HmacSHA256("clientId={clientId}&encryptUniqueId={encryptUniqueId}&timestamp={timestamp}"), URL-safe Base64(패딩 없음)
 * - encryptUniqueId: URL-safe Base64(IV 16바이트 + AES/CBC/PKCS5Padding 암호문), 평문은 UTF-8 이용자 식별자
 */
class NaverUnlinkNotice(
    private val clientId: String,
    clientSecret: String,
    private val clock: Clock,
) {
    private val key = MessageDigest.getInstance("MD5").digest(clientSecret.toByteArray(Charsets.UTF_8)).copyOf(BLOCK_SIZE)

    // 검증을 모두 통과하면 이용자 식별자, 아니면 null(처리하지 않는다)
    fun open(clientId: String, encryptUniqueId: String, timestamp: String, signature: String): String? {
        if (clientId != this.clientId) return null
        val sentAt = timestamp.toLongOrNull() ?: return null
        if (abs(clock.instant().epochSecond - sentAt) > MAX_SKEW.seconds) return null

        val base = "clientId=$clientId&encryptUniqueId=$encryptUniqueId&timestamp=$timestamp"
        val expected = Mac.getInstance(HMAC).apply { init(SecretKeySpec(key, HMAC)) }.doFinal(base.toByteArray(Charsets.UTF_8))
        // 문자열이 아니라 디코딩한 바이트를 상수 시간으로 비교한다. 패딩(=) 유무가 달라도 같은 서명으로 본다
        val given = decode(signature) ?: return null
        if (!MessageDigest.isEqual(expected, given)) return null

        val packed = decode(encryptUniqueId)?.takeIf { it.size > BLOCK_SIZE } ?: return null
        return try {
            Cipher.getInstance(AES_CBC).apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(packed, 0, BLOCK_SIZE)) }
                .doFinal(packed, BLOCK_SIZE, packed.size - BLOCK_SIZE)
                .toString(Charsets.UTF_8)
                .takeIf { it.isNotBlank() }
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    // 가이드 예제는 encodeBase64URLSafeString(패딩 없음)으로 만든다. Java URL 디코더는 패딩이 있어도 없어도 읽는다
    private fun decode(value: String): ByteArray? =
        try {
            Base64.getUrlDecoder().decode(value)
        } catch (e: IllegalArgumentException) {
            null
        }

    companion object {
        private const val BLOCK_SIZE = 16
        private const val HMAC = "HmacSHA256"
        private const val AES_CBC = "AES/CBC/PKCS5Padding"

        // 재전송 허용 범위. 서명에 timestamp가 들어 있어 이 시간이 지나면 가로챈 요청을 다시 보내도 거부된다.
        // 네이버는 재시도를 하지 않아(가이드 4.4.1) 정상 알림은 보낸 직후 도착한다. 남는 여유는 서버 시계 차이뿐이라 앞뒤 5분으로 둔다.
        // 같은 알림이 다시 와도 삭제는 멱등이지만, 그 사이 다시 가입한 회원이 지워질 수 있어 길게 두지 않는다.
        val MAX_SKEW: Duration = Duration.ofMinutes(5)
    }
}
