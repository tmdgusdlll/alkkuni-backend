package com.alkkuni.api.common

import org.springframework.http.HttpStatus

/**
 * 에러 코드. 이름은 대문자 스네이크, 공통 코드는 접두어 없이 두고 도메인 코드는 PRODUCT_NOT_FOUND처럼 도메인 이름을 앞에 붙인다.
 * 코드 이름은 프론트가 분기에 쓰므로 바꾸거나 지우지 않는다(REVIEW.md: 응답 필드 호환).
 * message는 사용자에게 보여도 되는 문장만 쓴다. 내부 예외 메시지는 응답에 넣지 않고 로그에만 남긴다.
 */
enum class ErrorCode(val status: HttpStatus, val message: String) {
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 대상을 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    // 권한 부족과 CSRF 토큰 누락·불일치가 함께 쓴다
    FORBIDDEN(HttpStatus.FORBIDDEN, "요청을 처리할 권한이 없습니다."),
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "제품을 찾을 수 없습니다."),
    DRAWER_FULL(HttpStatus.CONFLICT, "서랍이 가득 찼습니다. 다른 제품을 빼고 담아 주세요."),
    // 회원 단위 호출 제한(MemberRateLimit). 응답에 Retry-After(초)가 붙는다
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 잦습니다. 잠시 후 다시 시도해 주세요."),
    // 확인 메일은 회원마다 1분에 한 통, 하루 5통까지(EmailVerificationService)
    EMAIL_SEND_TOO_SOON(HttpStatus.TOO_MANY_REQUESTS, "확인 메일은 1분에 한 번, 하루 5번까지 보낼 수 있습니다. 잠시 후 다시 시도해 주세요."),
    // 확인 링크가 만료됐거나(24시간), 새 메일을 받아 이전 링크가 무효가 됐거나, 이미 쓴 링크
    EMAIL_TOKEN_INVALID(HttpStatus.BAD_REQUEST, "확인 링크가 만료되었거나 올바르지 않습니다. 이메일을 다시 입력해 주세요."),
    // 관리자 검수: 화면이 오래 열려 있는 사이 이미 처리된 후보·회수(AdminRecallService)
    ADMIN_ALREADY_PROCESSED(HttpStatus.CONFLICT, "이미 처리된 항목입니다. 화면을 새로고침해 주세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."),
    ;

    companion object {
        // Spring 내장 예외의 HTTP 상태를 코드로 바꾼다. 따로 코드가 없는 4xx(415 등)는 잘못된 요청으로 본다.
        fun from(status: Int): ErrorCode = when {
            status == 401 -> UNAUTHORIZED
            status == 403 -> FORBIDDEN
            status == 404 -> NOT_FOUND
            status == 405 -> METHOD_NOT_ALLOWED
            status >= 500 -> INTERNAL_ERROR
            else -> INVALID_INPUT
        }
    }
}
