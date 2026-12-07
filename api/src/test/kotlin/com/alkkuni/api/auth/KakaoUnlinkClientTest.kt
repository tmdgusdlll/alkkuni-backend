package com.alkkuni.api.auth

import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withServerError
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import kotlin.test.Test
import kotlin.test.assertFailsWith

class KakaoUnlinkClientTest {
    private val builder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(builder).build()
    private val client = KakaoUnlinkClient(builder, "test-kakao-admin-key")

    @Test
    fun `어드민 키로 회원번호를 지정해 연결을 끊는다`() {
        server.expect(requestTo("https://kapi.kakao.com/v1/user/unlink"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "KakaoAK test-kakao-admin-key"))
            .andExpect(header(HttpHeaders.CONTENT_TYPE, "application/x-www-form-urlencoded;charset=UTF-8"))
            .andExpect(content().formData(LinkedMultiValueMap(mapOf("target_id_type" to listOf("user_id"), "target_id" to listOf("4127")))))
            .andRespond(withSuccess("""{"id":4127}""", MediaType.APPLICATION_JSON))

        client.unlink("4127")

        server.verify()
    }

    @Test
    fun `카카오가 5xx면 예외로 알린다`() {
        server.expect(requestTo("https://kapi.kakao.com/v1/user/unlink")).andRespond(withServerError())
        assertFailsWith<RestClientException> { client.unlink("4127") }
    }

    @Test
    fun `빈 어드민 키로는 만들지 않는다`() {
        assertFailsWith<IllegalArgumentException> { KakaoUnlinkClient(RestClient.builder(), " ") }
    }
}
