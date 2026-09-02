# DB 스키마 변경 기록

`ddl-auto`를 안 쓰고 수동으로 실서버 DB에 반영하는 프로젝트라, 엔티티 변경으로 실제 테이블 구조가
바뀌어야 할 때마다 이 파일에 **날짜 + 실행한(할) 쿼리**를 그대로 누적 기록한다. 최신 항목이 맨 아래에
오도록 추가한다(작성 순서 = 실제 적용 순서).

각 항목 형식:

```
## YYYY-MM-DD — 한 줄 요약

<변경 이유 한두 줄>

\`\`\`sql
-- 실제 실행한(할) 쿼리
\`\`\`
```

---

## 2026-08-27 — 가입비/월회비 분리 + 팀 정기결제 테이블 추가

`Team`/`MemberRecruitment`에 `joinFee` 필드 추가, `PaymentRequest`에 `purpose`/`referenceUid` 추가
(캐시충전/팀 가입비 결제창 공용화), `TeamFeeSubscription`/`TeamFeePayment` 신규 테이블(월 회비
정기결제). `team_member.status` 컬럼 코멘트도 실제 상태값(PAYMENT_PENDING 등 추가됨)에 맞게 갱신.

```sql
-- team: 가입비 컬럼 추가
ALTER TABLE ttwijang.team
    ADD COLUMN join_fee int DEFAULT 0 NULL COMMENT '가입비' AFTER monthly_fee;

-- member_recruitment: 가입비 컬럼 추가
ALTER TABLE ttwijang.member_recruitment
    ADD COLUMN join_fee int NULL COMMENT '가입비' AFTER monthly_fee;

-- payment_request: 결제 용도 구분 컬럼 추가
ALTER TABLE ttwijang.payment_request
    ADD COLUMN purpose varchar(255) NULL COMMENT '결제 용도 (CASH_CHARGE, TEAM_JOIN_FEE)',
    ADD COLUMN reference_uid varchar(255) NULL COMMENT '용도별 참조 대상 (가입비면 팀 UID)';

-- team_fee_subscription: 신규 테이블 (월회비 정기결제 구독)
CREATE TABLE ttwijang.team_fee_subscription
(
    uid                varchar(36)                        not null
        primary key,
    team_uid            varchar(36)                        not null comment '팀 UID',
    user_uid            varchar(36)                        not null comment '회원 UID',
    customer_key        varchar(255)                       not null comment '이니시스 customerKey (userUid_teamUid)',
    billing_key         varchar(255)                       not null comment '정기결제 빌링키',
    card_company        varchar(255)                       null comment '카드사명',
    card_number_masked  varchar(255)                       null comment '카드번호(마스킹)',
    billing_day         int                                not null comment '매월 청구일',
    status              varchar(20)                        not null comment 'ACTIVE, CANCELLED',
    created_date        datetime default CURRENT_TIMESTAMP null
);

-- team_fee_payment: 신규 테이블 (월회비 청구 내역)
CREATE TABLE ttwijang.team_fee_payment
(
    uid              varchar(36)                        not null
        primary key,
    subscription_uid varchar(36)                        not null comment '구독 UID',
    team_uid         varchar(36)                        not null comment '팀 UID',
    user_uid         varchar(36)                        not null comment '회원 UID',
    amount           int                                not null comment '청구 금액',
    period           varchar(7)                         not null comment '청구 월 (YYYY-MM)',
    status           varchar(20)                        not null comment 'PAID, FAILED',
    toss_payment_key varchar(255)                       null comment '이니시스 거래번호(tid) — 컬럼명은 레거시',
    paid_date        datetime                           null,
    fail_reason      varchar(500)                       null,
    created_date     datetime default CURRENT_TIMESTAMP null
);

-- team_member.status 코멘트 최신화 (PAYMENT_PENDING 등 추가된 상태값 반영)
ALTER TABLE ttwijang.team_member
    MODIFY COLUMN status varchar(20) DEFAULT 'PENDING' NULL
        COMMENT 'PENDING, PAYMENT_PENDING, APPROVED, REJECTED, LEAVE_PENDING';
```

## 2026-09-02 — 캐시(포인트) 유효기간 소멸 기능

무기한 보유가 PG 입점 조건에 걸려 캐시에 유효기간(1년)을 도입. 잔액 변동 시마다 소멸일이
갱신되고, 소멸 30일 전 알림 후 만료되면 잔액을 소멸시킴(`CashExpiryService`).

```sql
-- cash_wallet: 소멸 예정일 + 사전 알림 발송 여부
ALTER TABLE ttwijang.cash_wallet
    ADD COLUMN expire_date datetime NULL COMMENT '캐시 소멸 예정일 (잔액 변동 시 갱신)',
    ADD COLUMN expire_notice_sent tinyint(1) DEFAULT 0 NOT NULL COMMENT '소멸 예정 사전 알림 발송 여부';

-- 소멸 배치가 매일 조회하므로 인덱스 추가
CREATE INDEX idx_cash_wallet_expire ON ttwijang.cash_wallet (expire_date);

-- 기존 지갑에 소멸일 부여 — 시행일 기준으로 1년을 새로 부여(소급 적용하면 시행 즉시
-- 소멸되는 사용자가 생기므로). 잔액이 있는 지갑만 대상.
UPDATE ttwijang.cash_wallet
   SET expire_date = DATE_ADD(NOW(), INTERVAL 12 MONTH)
 WHERE balance > 0 AND expire_date IS NULL;
```
