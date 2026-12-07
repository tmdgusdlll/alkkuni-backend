-- 서랍(3단계 B). 회원이 담은 제품. 4단계 회수 알림이 이 표로 받을 회원을 찾는다.
-- 같은 제품은 한 번만 담긴다. 한도(회원당 20개)는 앱이 회원 행을 잠그고 센다(DrawerService).
CREATE TABLE drawer_item (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- 탈퇴(3단계 C) 때 회원과 함께 지운다
    member_id  BIGINT    NOT NULL REFERENCES member (id) ON DELETE CASCADE,
    -- 제품은 지우지 않고 status로 표시하므로(PLANNING.md "Product") CASCADE가 필요 없다
    product_id BIGINT    NOT NULL REFERENCES product (id),
    created_at TIMESTAMP NOT NULL,
    UNIQUE (member_id, product_id)
);

-- 회수 알림(4단계)이 회수된 제품을 담은 회원을 찾는다. 회원별 조회는 위 UNIQUE 인덱스(member_id 먼저)가 맡는다.
CREATE INDEX idx_drawer_item_product_id ON drawer_item (product_id);
