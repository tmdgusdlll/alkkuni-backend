package com.alkkuni.core.member.enums

enum class MemberRole { USER, ADMIN }

// 이름은 Spring OAuth2 registrationId(kakao·naver·google)를 대문자로 바꾼 값이다. 바꾸면 DB 값과 어긋난다.
enum class AuthProvider { KAKAO, NAVER, GOOGLE }
