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


---

## 2026-10-30 — 이니시스 지급대행 연동 + 정산 원장(`settlement_item`) 도입

팀 정산금을 KG이니시스 지급대행(AML) API로 실제 송금하도록 바꾸면서, 어떤 결제 건이 어떤 정산서로 나갔는지
건 단위로 기록하는 원장 테이블을 추가했다(이중 지급 방지 + 늦게 정산 가능해진 건 이월). 자세한 규칙은
`api/settlement/CLAUDE.md` 참고. **배포 전에 반드시 아래 순서대로 실행해야 함** — 엔티티가 새 컬럼을 읽으므로
없으면 정산 화면 전체가 SQL 오류로 실패한다.

**0) 사전 점검** — 결과를 보고 진행할 것.

```sql
-- (a) 같은 팀·같은 달 정산서가 2개 이상이면 아래 UNIQUE 추가가 실패한다 → 0행이어야 함
SELECT team_uid, period, COUNT(*) FROM ttwijang.settlement GROUP BY team_uid, period HAVING COUNT(*) > 1;
-- (b) 기존 정산서 수 — 0이 아니면 4) 백필을 반드시 실행
SELECT status, COUNT(*), SUM(total_amount) FROM ttwijang.settlement GROUP BY status;
```

**1)~3) 스키마**

```sql-- 1) 정산 건별 원장 — 어떤 결제 건이 어떤 정산서로 지급됐는지. UNIQUE(source_type, source_uid)가 이중 지급을 DB 레벨에서 막는다.
CREATE TABLE IF NOT EXISTS ttwijang.settlement_item (
  id BIGINT NOT NULL AUTO_INCREMENT,
  settlement_uid VARCHAR(50) NOT NULL,
  source_type VARCHAR(20) NOT NULL COMMENT 'CASH(cash_transaction.uid) | TEAM_FEE(team_fee_payment.uid)',
  source_uid VARCHAR(255) NOT NULL,
  item_type VARCHAR(20) NOT NULL COMMENT 'MATCH | MONTHLY_FEE | JOIN_FEE',
  amount INT NOT NULL COMMENT '환불 건은 음수',
  PRIMARY KEY (id),
  UNIQUE KEY uk_settlement_item_source (source_type, source_uid),
  KEY idx_settlement_item_settlement (settlement_uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2) 팀별 이니시스 지급대행 서브몰 정보
CREATE TABLE IF NOT EXISTS ttwijang.team_payout_account (
  id BIGINT NOT NULL AUTO_INCREMENT,
  team_uid VARCHAR(50) NOT NULL,
  mall_id VARCHAR(20) NULL COMMENT '이니시스 idMall — TW + id 8자리',
  company_name VARCHAR(50) NOT NULL,
  business_no VARCHAR(10) NULL,
  boss_name VARCHAR(30) NOT NULL,
  account_holder VARCHAR(50) NOT NULL,
  bank_code VARCHAR(3) NOT NULL,
  account_no VARCHAR(20) NOT NULL,
  phone VARCHAR(20) NOT NULL,
  email VARCHAR(60) NOT NULL,
  birth_date VARCHAR(8) NOT NULL COMMENT 'yyyyMMdd',
  status VARCHAR(20) NOT NULL DEFAULT 'NOT_REGISTERED' COMMENT 'NOT_REGISTERED | REGISTERED | FAILED',
  result_code VARCHAR(10) NULL,
  result_msg VARCHAR(255) NULL,
  registered_at DATETIME NULL,
  updated_date DATETIME NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_team_payout_account_team (team_uid),
  UNIQUE KEY uk_team_payout_account_mall (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3) 정산서 지급 정보
ALTER TABLE ttwijang.settlement
  ADD COLUMN payout_method VARCHAR(10) NULL COMMENT 'INICIS | MANUAL',
  ADD COLUMN payout_mall_id VARCHAR(20) NULL,
  ADD COLUMN payout_bank_code VARCHAR(3) NULL,
  ADD COLUMN payout_account_no VARCHAR(20) NULL,
  ADD COLUMN payout_account_holder VARCHAR(50) NULL,
  ADD COLUMN payout_date VARCHAR(8) NULL COMMENT '이니시스 dtPay yyyyMMdd',
  ADD COLUMN payout_request_id VARCHAR(80) NULL,
  ADD COLUMN payout_requested_at DATETIME NULL,
  ADD COLUMN payout_result_code VARCHAR(10) NULL,
  ADD COLUMN payout_result_msg VARCHAR(255) NULL,
  ADD UNIQUE KEY uk_settlement_team_period (team_uid, period);

-- 4) 지급 자동 요청 플래그
ALTER TABLE ttwijang.settlement_config
  ADD COLUMN auto_payout_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'ON이면 자동 생성된 정산서를 이니시스 지급대행으로 바로 지급 요청';
```

**4) 기존 정산서 백필** — 0-(b)가 0이면 생략.
옛 정산서는 원장 없이 금액만 저장돼 있어서, 백필하지 않으면 그 정산서에 포함됐던 결제 건이 새 로직에서
"미정산"으로 보이고 **다음 정산서에 다시 담겨 이중 지급된다.** 옛 집계 조건(결제월 = 정산 기간, 매치는
정산서 생성일 기준 N일 경과 + 완료)을 그대로 재현해 원장에 넣는다. (N = 현재 `settlement_days` — 그사이 바꾼 적
있으면 당시 값으로 바꿔 실행)

```sql
INSERT INTO ttwijang.settlement_item (settlement_uid, source_type, source_uid, item_type, amount)
SELECT s.uid, 'CASH', ct.uid, 'MATCH', ct.amount
FROM ttwijang.settlement s
JOIN ttwijang.futsal_match fm ON fm.host_team_uid = s.team_uid
JOIN ttwijang.cash_transaction ct ON ct.reference_uid = fm.uid AND ct.type = 'USE' AND ct.reference_type = 'MATCH'
WHERE fm.status = 'COMPLETED'
  AND fm.match_date <= DATE_SUB(DATE(s.created_date), INTERVAL (SELECT settlement_days FROM ttwijang.settlement_config WHERE id = 1) DAY)
  AND DATE_FORMAT(ct.created_date, '%Y-%m') = s.period
UNION ALL
SELECT s.uid, 'TEAM_FEE', tfp.uid, 'MONTHLY_FEE', tfp.amount
FROM ttwijang.settlement s
JOIN ttwijang.team_fee_payment tfp ON tfp.team_uid = s.team_uid
WHERE tfp.status = 'PAID'
  AND (tfp.toss_payment_key IS NULL OR tfp.toss_payment_key NOT LIKE '%INIBillTst%')
  AND DATE_FORMAT(tfp.paid_date, '%Y-%m') = s.period
UNION ALL
SELECT s.uid, 'CASH', ct.uid, 'JOIN_FEE', ct.amount
FROM ttwijang.settlement s
JOIN ttwijang.cash_transaction ct ON ct.reference_uid = s.team_uid AND ct.type = 'USE' AND ct.reference_type = 'TEAM_JOIN_FEE'
WHERE DATE_FORMAT(ct.created_date, '%Y-%m') = s.period;

-- 옛 정산은 신청 취소 환불을 빼지 않고 지급했다. 그 환불 건을 그대로 두면 다음 정산서에서 음수로
-- 차감(=사후 회수)되므로, 옛 정산서에 들어간 매치의 환불 건도 "이미 처리됨"으로 묶어 둔다.
-- (회수하고 싶으면 이 INSERT를 건너뛰면 된다 — 다음 정산서에서 그만큼 빠진다)
INSERT INTO ttwijang.settlement_item (settlement_uid, source_type, source_uid, item_type, amount)
SELECT DISTINCT si.settlement_uid, 'CASH', r.uid, 'MATCH', -r.amount
FROM ttwijang.settlement_item si
JOIN ttwijang.cash_transaction u ON u.uid = si.source_uid AND si.source_type = 'CASH' AND si.item_type = 'MATCH'
JOIN ttwijang.cash_transaction r ON r.reference_uid = u.reference_uid AND r.user_uid = u.user_uid
  AND r.type = 'REFUND' AND r.reference_type = 'MATCH'
WHERE NOT EXISTS (SELECT 1 FROM ttwijang.settlement_item x WHERE x.source_type = 'CASH' AND x.source_uid = r.uid);

-- 검증: 옛 정산서 금액과 백필한 원장(결제 건) 합계 비교 → **0행이어야 정상**.
SELECT s.uid, s.team_name, s.period, s.status, s.total_amount,
       COALESCE(SUM(CASE WHEN si.amount > 0 THEN si.amount END), 0) AS ledger_paid_items
FROM ttwijang.settlement s LEFT JOIN ttwijang.settlement_item si ON si.settlement_uid = s.uid
GROUP BY s.uid HAVING s.total_amount <> ledger_paid_items;
```

> ⚠️ 위 검증에 행이 나오면 **사람이 판단해야 한다** (로컬에서 실제로 재현됨, 2026-10-30).
> 백필은 매치 완료 여부를 *지금* 상태로 보기 때문에, 옛 정산서를 만들 당시엔 아직 완료 처리 전이라 **실제로는
> 지급되지 않은 매치 참가비**까지 "지급됨"으로 묶을 수 있다(원장 합계 > 정산서 금액). 그대로 두면 그 금액은
> 영영 팀에 지급되지 않는다. 아래로 해당 정산서의 원장을 보고, 실제 지급액(`total_amount`)에 포함되지 않았던
> 건을 `DELETE FROM ttwijang.settlement_item WHERE id = ?`로 빼면 다음 정산서에 담긴다.
> 반대로 원장 합계 < 정산서 금액이면 정산서 생성 후 결제가 취소·변경된 것이다 — 이미 나간 돈이므로 그대로 둔다.
>
> ```sql
> SELECT si.id, si.settlement_uid, si.item_type, si.amount, ct.created_date, fm.match_date, fm.stadium_name
> FROM ttwijang.settlement_item si
> LEFT JOIN ttwijang.cash_transaction ct ON si.source_type = 'CASH' AND ct.uid = si.source_uid
> LEFT JOIN ttwijang.futsal_match fm ON fm.uid = ct.reference_uid
> WHERE si.settlement_uid = '<검증에서 나온 uid>' ORDER BY fm.match_date;
> ```

> ⚠️ 옛 정산서 중 **PENDING(지급 전)** 상태가 있으면 금액과 원장이 다를 수 있다. 지급 요청 시 금액 불일치로
> 막히므로, 관리자 화면에서 "정산서 취소" 후 다시 생성하면 새 규칙(원장 합계)으로 금액이 잡힌다.

## 2026-11-17 — 정산 수수료(수수료율 3.2% + 송금 수수료 500원) 도입

팀 정산금을 전액 지급하면 이니시스 카드 결제 수수료·지급대행 건당 수수료(500원)를 회사가 떠안아 정산할수록 손해가 난다.
정산서 합계에서 수수료율(기본 3.2%, 원 미만 버림)과 송금 수수료(기본 500원)를 떼고 지급하도록 바꿨다.
정산서마다 그 시점의 수수료를 스냅샷으로 저장하므로 설정을 바꿔도 이미 만든 정산서 금액은 그대로다.
`settlement.total_amount`는 이제 **실지급액**이고, 원장 합계는 `gross_amount`에 저장된다.
기존 정산서는 새 컬럼이 NULL(= 수수료 없음, total_amount가 곧 원장 합계)로 남으며 코드가 그렇게 해석한다.
**2026-10-30 항목을 먼저 실행한 뒤** 이 항목을 실행할 것.

```sql
ALTER TABLE ttwijang.settlement_config
  ADD COLUMN fee_rate DECIMAL(5,2) NOT NULL DEFAULT 3.20 COMMENT '정산 수수료율(%)',
  ADD COLUMN transfer_fee INT NOT NULL DEFAULT 500 COMMENT '송금 수수료(원, 정산서 1건당)';

ALTER TABLE ttwijang.settlement
  ADD COLUMN gross_amount INT NULL COMMENT '원장 합계(수수료 전). NULL이면 수수료 도입 전 정산서' AFTER total_amount,
  ADD COLUMN fee_rate DECIMAL(5,2) NULL COMMENT '생성 시점 수수료율(%) 스냅샷' AFTER gross_amount,
  ADD COLUMN fee_amount INT NULL COMMENT '수수료율로 뗀 금액(원 미만 버림)' AFTER fee_rate,
  ADD COLUMN transfer_fee INT NULL COMMENT '송금 수수료(원) 스냅샷' AFTER fee_amount;
```

> ⚠️ 이 시점에 **지급 전(PENDING/FAILED) 정산서**가 있으면 수수료 없이 전액으로 만들어진 정산서다.
> 수수료를 적용하려면 관리자 화면에서 "정산서 취소" 후 다시 생성할 것(원장이 풀렸다가 새 규칙으로 다시 담긴다).
>
> ```sql
> SELECT uid, team_name, period, status, total_amount FROM ttwijang.settlement
> WHERE status IN ('PENDING', 'FAILED') AND gross_amount IS NULL;
> ```

같은 배포에서 **팀 광고비(`cash_transaction.reference_type='SPONSORSHIP'`)가 정산 대상에 추가**됐다(스키마 변경 없음).
2026-11-01 이후 결제분만 담긴다 — 그 이전 광고비는 소급하지 않고 회사 수익으로 남는다(`SettlementRepository.SPONSORSHIP_SELECT`).

---

## 2026-12-06 — 실서버 적용 상태 점검 (스키마 변경 없음)

배포 전 점검. 실서버(`ttwijang`)를 로컬과 비교한 결과 위 항목은 모두 적용돼 있었다.
- 컬럼 720개·인덱스 188개 일치(차이: `settlement_config.auto_settle_enabled` 기본값이 실서버만 0 — 무해, 그대로 둠)
- 엔티티 필드 전체가 실서버 컬럼에 존재(`Post.ownerUid`·`likeCount`는 `@Formula`라 컬럼 아님)
- 데이터 보정 확인: lot 불일치 지갑 0, 정산서-원장 불일치 0, 수수료 없는 지급 전 정산서 0, `auto_settle_day` = 10
- 미적용이던 2026-09-16 코멘트 갱신(선택 항목)만 실행했다:

```sql
ALTER TABLE ttwijang.team_fee_subscription
  MODIFY COLUMN status VARCHAR(20) NOT NULL
  COMMENT 'PENDING:빌키발급 완료·첫 청구 전, ACTIVE:정기결제 진행중, CANCELLED:해지', ALGORITHM=INSTANT;
```

2026-11-30 ~ 12-04 코드 수정(브랜치 `fix/full-review-2026-12`)은 스키마 변경이 없다(`User.userPassword`에 `@JsonIgnore`만 추가).

## 2026-12-06 — 게스트 모집 성별·연령 값 보정 (데이터만, 실서버 적용 완료)

게스트 모집 등록 화면이 성별을 남자=1·여자=2·무관=0, 연령을 10·20·30…으로 보내 서버 기준(0=남자·1=여자·2=무관, 비트마스크 1·2·4·8·16)과
어긋나게 저장됐다. 화면 수정과 함께 기존 9건을 되돌렸다(updated_date 유지). 보정 전 값은 uid별로 아래와 같다.
gender 1→0: fb23d55f, d7d38b88, 1ee730bd, 041dcd45, a43cbf06, 2dd43ef4 / 0→2: 7a5d7872, 0e910b0d / 2→1 + age 30→4: 21752645

```sql
UPDATE guest_recruitment
SET gender_type = CASE gender_type WHEN 1 THEN 0 WHEN 2 THEN 1 WHEN 0 THEN 2 END,
    age_groups  = CASE age_groups WHEN 10 THEN 1 WHEN 20 THEN 2 WHEN 30 THEN 4 WHEN 40 THEN 8 WHEN 50 THEN 16 ELSE age_groups END,
    updated_date = updated_date
WHERE uid IN (/* 위 9건 */);
```

## 2026-12-06 — 실서버 리그 2개 복구 (데이터만, 실서버 적용 완료)

QA 자동 점검 스크립트(`qa/e2e/t07_admin_write.py`)의 관리자 '리그 삭제' 단계가 선택자를 너무 넓게 잡아
[QA] 리그 대신 **실제 리그의 삭제 버튼**을 눌렀다(12:43 `[2026년] 제 1회 뛰장 리그`, 14:18 `2027 진주 월드 리그`).
`deleteLeague`는 하드 삭제라 binlog(`binlog.000337`)의 삭제 전 행 이미지로 INSERT를 만들어 되살렸다(uid 그대로).
- 제 1회: league 1 · league_team 4 · league_match 24 · league_match_score_submission 36
- 2027 진주 월드 리그: league 1 (배너 `[진주] 2027년 1회 뛰장 리그`의 league_uid가 다시 연결됨)
- 같은 날 13:35~13:51 관리자 화면에서 지워진 `[월드배] 목요일 제 1회 리그`·`[2026년] 제 2회 뛰장 리그`·리그 배너 3개·팀 광고 배너 3개는
  테스트가 아니라 수동 작업으로 보여 복구하지 않았다.
- 스크립트는 '[QA]'가 든 표 한 줄을 정확히 하나 찾았을 때만 삭제하도록 고쳤다.

## 2026-12-15 — 매치 스코어 입력 권한 위임 컬럼 추가 (실서버 적용 완료)

주최 팀 운영진이 경기마다 참석자 1명(팀 신청자, 게스트 제외)에게 스코어 입력을 맡긴다(`FutsalMatch.scoreDelegateUid`).
NULL이면 운영진만 입력. 위임받은 사람이 신청을 취소하면 권한도 사라진다(코드에서 매번 확인).

```sql
ALTER TABLE ttwijang.futsal_match
  ADD COLUMN score_delegate_uid VARCHAR(36) NULL COMMENT '스코어 입력 위임받은 참석자 UID(게스트 제외)' AFTER away_score,
  ALGORITHM=INSTANT;
```
