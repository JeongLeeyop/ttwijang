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

PG 입점 조건이 "포인트충전 소진기한은 결제한 시점부터 1년 이내, 1년 이상 사용 가능하면 입점불가"라
캐시에 유효기간을 도입. 소멸일은 **충전 건별로 그 충전일 기준**이며 이후 사용해도 연장되지 않음
(지갑 단위로 최종 활동일마다 갱신하면 계속 이용하는 사용자가 무기한 보유하게 되어 조건 위반).
사용 시 소멸이 임박한 건부터 차감(FIFO)하고, 소멸 30일 전 알림 후 만료분을 소멸시킴
(`CashExpiryService`).

```sql
-- cash_transaction: 충전/적립 건을 소멸 관리 단위(lot)로 쓰기 위한 컬럼
ALTER TABLE ttwijang.cash_transaction
    ADD COLUMN remaining_amount int NULL COMMENT '이 충전/적립 건에서 아직 소진되지 않은 금액',
    ADD COLUMN expire_date datetime NULL COMMENT '이 건의 소멸 예정일 (충전일 + 유효기간)',
    ADD COLUMN expire_notice_sent tinyint(1) DEFAULT 0 NOT NULL COMMENT '소멸 예정 사전 알림 발송 여부';

-- 소멸 배치와 FIFO 차감이 매번 조회하므로 인덱스 추가
CREATE INDEX idx_cash_transaction_expire ON ttwijang.cash_transaction (expire_date, remaining_amount);

-- ⚠️ 기존 데이터 보정 — ALTER만 하고 이걸 빠뜨리면 기존 사용자가 잔액을 "쓸 수 없게" 됨.
-- 사용 가능 잔액을 lot의 remaining_amount 합계로 계산하는데(CashService.usableBalance),
-- 과거 건은 remaining_amount가 NULL이라 합계가 0이 되기 때문. 반드시 ALTER와 같이 실행할 것.
--
-- 충전일에 소급 적용하면 1년 지난 건이 시행 즉시 소멸되어 민원이 되므로 시행일 기준 1년을 새로 부여.
-- 과거 건별 소진 이력은 복원할 수 없으므로, 지갑당 "가장 최근 충전/적립 건 딱 하나"에 현재 잔액
-- 전체를 몰아 넣는다. GROUP_CONCAT+SUBSTRING_INDEX로 지갑당 1건만 고르는 게 핵심 —
-- 이게 없으면 그 지갑의 모든 충전 건에 잔액이 들어가 중복 계상된다.
UPDATE ttwijang.cash_transaction ct
  JOIN (
        SELECT wallet_uid,
               SUBSTRING_INDEX(GROUP_CONCAT(uid ORDER BY created_date DESC, uid DESC), ',', 1) AS pick_uid
          FROM ttwijang.cash_transaction
         WHERE type IN ('CHARGE', 'EARN')
         GROUP BY wallet_uid
       ) p ON p.pick_uid = ct.uid
  JOIN ttwijang.cash_wallet w ON w.uid = ct.wallet_uid
   SET ct.remaining_amount   = w.balance,
       ct.expire_date        = DATE_ADD(NOW(), INTERVAL 12 MONTH),
       ct.expire_notice_sent = 0
 WHERE w.balance > 0;

-- 잔액은 있는데 충전/적립 건이 아예 없는 지갑(환불로만 잔액이 생긴 경우 등)은 위 UPDATE가
-- 잡지 못하므로 lot을 새로 만들어 준다.
INSERT INTO ttwijang.cash_transaction
    (uid, wallet_uid, user_uid, type, amount, balance_after, description,
     remaining_amount, expire_date, expire_notice_sent, status, created_date)
SELECT UUID(), w.uid, w.user_uid, 'EARN', w.balance, w.balance,
       '유효기간 도입 전 보유 캐시 (소멸 관리용)',
       w.balance, DATE_ADD(NOW(), INTERVAL 12 MONTH), 0, 'COMPLETED', NOW()
  FROM ttwijang.cash_wallet w
 WHERE w.balance > 0
   AND NOT EXISTS (SELECT 1 FROM ttwijang.cash_transaction t
                    WHERE t.wallet_uid = w.uid AND t.type IN ('CHARGE', 'EARN'));
```

> **보정 후 반드시 검증** — 지갑 잔액과 lot 합계가 어긋난 지갑을 찾는 쿼리. **0건이어야 정상**이고,
> 나오면 사용 가능 잔액이 실제 잔액과 달라진다(많으면 공짜로 더 쓰게 되고, 적으면 못 쓰게 됨).
> ```sql
> SELECT w.uid, w.balance, COALESCE(SUM(t.remaining_amount), 0) AS lot_sum
>   FROM ttwijang.cash_wallet w
>   LEFT JOIN ttwijang.cash_transaction t
>          ON t.wallet_uid = w.uid AND t.remaining_amount > 0
>  GROUP BY w.uid, w.balance
> HAVING w.balance <> lot_sum;
> ```

---

## 2026-09-16 — 정기결제 구독에 PENDING(첫 청구 전) 상태 추가

이니시스 매뉴얼이 "빌링키발급과 빌링승인 API를 반드시 분리하여 연동"(결과페이지 새로고침 시
중복결제)하라고 요구해서, returnUrl에서는 빌키만 저장하고 첫 달 청구를 별도 요청으로 분리했다.
그 사이 상태를 나타내는 `PENDING`이 `TeamFeeSubscription.SubscriptionStatus`에 추가됐다.

**스키마 변경(ALTER)은 필요 없다** — `team_fee_subscription.status`가 `varchar(20)`이라 `'PENDING'`이
그대로 들어간다. 아래는 컬럼 설명을 실제 값과 맞추기 위한 코멘트 갱신뿐이며, 실행하지 않아도
기능은 정상 동작한다(다음에 스키마만 보고 상태값을 파악할 사람을 위한 기록).

```sql
ALTER TABLE ttwijang.team_fee_subscription
  MODIFY COLUMN status VARCHAR(20) NOT NULL
  COMMENT 'PENDING:빌키발급 완료·첫 청구 전, ACTIVE:정기결제 진행중, CANCELLED:해지';
```

> 기존 데이터 보정은 필요 없음 — 이미 있는 구독은 전부 첫 청구까지 끝난 건이라 `ACTIVE`/`CANCELLED`가
> 맞다. `PENDING`은 이 변경 이후에 새로 등록되는 건에만 생긴다.

---

## 2026-09-16 — 정산 자동이체(Toss 페이아웃) 제거 → 정산서 자동 생성으로 의미 변경

PG를 KG이니시스로 옮기면서 Toss 페이아웃 자동이체를 제거했다. **이니시스는 수납 PG라 지급대행을
제공하지 않고**, Toss 페이아웃은 Enterprise 계약이 필요한데다 `toss.secret-key`가 테스트 키라
실제로 동작한 적도 없다. 지급은 관리자가 은행에서 직접 이체하고 완료 처리하는 방식으로 일원화.

그래서 `settlement_config.use_toss_payout` 컬럼의 의미가 바뀌었다:
- 이전: ON이면 매월 N일에 Toss API로 **자동 이체 + 완료 처리**
- 이후: ON이면 매월 N일에 전월 **정산서를 '대기(PENDING)'로 생성만** 함. 이체·완료는 수동.
  (돈을 보내지도 않고 COMPLETED로 찍으면 지급된 적 없는 정산이 완료로 남으므로 자동 완료는 제거)

```sql
ALTER TABLE ttwijang.settlement_config
  CHANGE COLUMN use_toss_payout auto_settle_enabled TINYINT(1) NOT NULL
  COMMENT 'ON이면 매월 auto_settle_day일에 전월 정산서를 PENDING으로 자동 생성 (이체/완료는 수동)';

-- 자동 정산일 기본값 조정: 이니시스 가맹점 정산금 입금일이 매월 8일이라 그 전에 팀 지급 작업이
-- 뜨면 이체할 재원이 없다. 기존 값이 8일 이전이면 10일로 옮긴다.
UPDATE ttwijang.settlement_config
   SET auto_settle_day = 10
 WHERE auto_settle_day IS NULL OR auto_settle_day < 10;
```

> 컬럼명을 안 바꾸고 두면 코드(`autoSettleEnabled`)와 스키마(`use_toss_payout`)가 어긋나 매핑
> 오류가 난다. **이 ALTER는 반드시 실행해야 함**(앞선 항목들과 달리 선택 사항이 아님).

---

## 2026-09-30 — 회원 탈퇴 사유 기록 테이블 (`withdraw_history`) 확인

회원 탈퇴를 익명화 방식으로 바꾸면서 `WithdrawHistory` 엔티티를 실제로 저장하기 시작했다.
로컬 DB에는 테이블이 이미 있으나 운영 DB에 있는지 확인되지 않아 `IF NOT EXISTS`로 기록한다.
`user` 테이블은 변경 없음(기존 `withdraw_status` 컬럼 사용).

```sql
CREATE TABLE IF NOT EXISTS ttwijang.withdraw_history (
  idx INT NOT NULL AUTO_INCREMENT,
  create_date DATETIME NULL,
  reason VARCHAR(255) NULL,
  user_id VARCHAR(255) NULL,
  user_name VARCHAR(255) NULL,
  user_uid VARCHAR(255) NULL,
  PRIMARY KEY (idx)
);
```


---

## 2026-10-20 — 게시글/댓글 신고(`content_report`)·사용자 차단(`user_block`) 테이블 추가

App Store 심사 1.2(사용자 생성 콘텐츠) 대응으로 팀 게시글·댓글 신고와 사용자 차단 기능을 추가했다.
`PostQuery`(팀 게시글 목록)가 두 테이블을 조회하므로 **배포 전에 반드시 실행해야 함** — 없으면 팀
게시글 목록 조회가 SQL 오류로 실패한다.

```sql
CREATE TABLE IF NOT EXISTS ttwijang.content_report (
  uid VARCHAR(255) NOT NULL,
  target_type VARCHAR(20) NOT NULL,
  target_uid VARCHAR(255) NOT NULL,
  target_user_uid VARCHAR(255) NULL,
  target_content TEXT NULL,
  reporter_uid VARCHAR(255) NOT NULL,
  reason VARCHAR(50) NULL,
  reason_detail VARCHAR(500) NULL,
  status VARCHAR(20) NOT NULL,
  create_date DATETIME NULL,
  process_date DATETIME NULL,
  PRIMARY KEY (uid),
  KEY idx_content_report_reporter (reporter_uid, target_type),
  KEY idx_content_report_target (target_type, target_uid),
  KEY idx_content_report_status (status)
);

CREATE TABLE IF NOT EXISTS ttwijang.user_block (
  uid VARCHAR(255) NOT NULL,
  blocker_uid VARCHAR(255) NOT NULL,
  blocked_uid VARCHAR(255) NOT NULL,
  create_date DATETIME NULL,
  PRIMARY KEY (uid),
  UNIQUE KEY uk_user_block (blocker_uid, blocked_uid)
);
```
