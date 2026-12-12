-- 회수 매칭(4단계 PR ①, PLANNING.md "회수 매칭·알림"). 회수 1건을 제품 1개에 연결한다. 서랍은 보지 않는다(발송 batch가 본다).
ALTER TABLE recall
    -- 회수는 지우지 않고 제품도 status로 표시만 하므로(PLANNING.md "Product") CASCADE가 필요 없다
    ADD COLUMN product_id   BIGINT REFERENCES product (id),
    -- AUTO_MATCHED / PENDING_REVIEW / NO_MATCH / CONFIRMED.
    -- NULL은 매칭 대상이 아니거나(건강기능식품이 아닌 회수) 아직 매칭 전(수집 직후 매칭이 실패한 날)이다
    ADD COLUMN match_status VARCHAR(20),
    -- 제품에 연결된 시각(KST). 발송 batch가 이 시각 전에 담긴 서랍에만 메일을 보낸다
    ADD COLUMN matched_at   TIMESTAMP;

-- 제품 상세가 회수 이력을 찾는다
CREATE INDEX idx_recall_product_id ON recall (product_id);

-- 번호로 연결되지 않은 회수의 제품 후보(이름 trigram 유사도 0.4 이상 상위 5개). 관리자가 수락·거절한다(PR ④)
CREATE TABLE recall_match_candidate (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recall_id  BIGINT        NOT NULL REFERENCES recall (id),
    product_id BIGINT        NOT NULL REFERENCES product (id),
    score      NUMERIC(4, 3) NOT NULL, -- 제품명 similarity()
    status     VARCHAR(20)   NOT NULL, -- PENDING / ACCEPTED / REJECTED
    created_at TIMESTAMP     NOT NULL,
    -- 매일 다시 맞출 때 같은 후보가 또 생기지 않고, 거절한 후보도 되살아나지 않는다
    UNIQUE (recall_id, product_id)
);

-- 지금 신고번호로 연결되는 회수는 배포 때 바로 연결한다. 상세 조회가 product_id 기준으로 바뀌므로,
-- 첫 매칭 실행(다음 날 새벽 수집) 전까지 상세 화면의 회수 이력이 비지 않게 한다. 규칙은 RecallMatcher와 같다.
UPDATE recall r
SET product_id   = p.id,
    match_status = 'AUTO_MATCHED',
    matched_at   = now() AT TIME ZONE 'Asia/Seoul'
FROM product p
WHERE r.report_no = p.report_no
  AND r.product_type = '건강기능식품';
