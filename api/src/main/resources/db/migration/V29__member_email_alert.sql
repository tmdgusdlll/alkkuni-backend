-- 회수 알림 이메일(4단계 PR ②, PLANNING.md "회수 매칭·알림"). 직접 입력한 주소는 확인 메일의 링크를 눌러야 member.email이 된다.

-- true면 회원이 직접 입력하고 확인한 주소다. 로그인 때 제공자 이메일로 덮지 않는다(Member.syncProfile)
ALTER TABLE member ADD COLUMN email_from_user BOOLEAN NOT NULL DEFAULT false;
-- 회수 알림 끄기. 기본은 켬: 서랍 제품 회수 알림은 이 서비스의 핵심 기능이고 광고가 아니다. 발송 batch(PR ③)가 false인 회원을 뺀다
ALTER TABLE member ADD COLUMN recall_alert_enabled BOOLEAN NOT NULL DEFAULT true;

-- 확인 대기 중인 주소. 회원당 한 줄이고, 확인하면 토큰만 비우고 행은 남긴다(하루 발송 횟수를 이어서 센다)
CREATE TABLE email_verification (
    member_id  BIGINT       PRIMARY KEY REFERENCES member (id) ON DELETE CASCADE,
    email      VARCHAR(254),
    -- 링크 토큰의 SHA-256(hex). 토큰 원문은 메일에만 있고 DB에는 두지 않는다(DB가 새도 링크를 만들 수 없게)
    token_hash VARCHAR(64),
    expires_at TIMESTAMP,
    -- 마지막 발송 시각과 그날(KST) 발송 횟수. 남의 주소로 메일을 쏟아붓는 것을 막는다(EmailVerificationService)
    sent_at    TIMESTAMP    NOT NULL,
    sent_date  DATE         NOT NULL,
    sent_count INT          NOT NULL
);

CREATE UNIQUE INDEX idx_email_verification_token_hash ON email_verification (token_hash) WHERE token_hash IS NOT NULL;
