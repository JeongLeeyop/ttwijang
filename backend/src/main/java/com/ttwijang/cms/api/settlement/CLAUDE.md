# Settlement 도메인 (팀 정산)

플랫폼에 들어온 돈 중 **팀 운영자 몫**을 월별로 모아 계좌로 지급하는 도메인.
돈의 귀속을 결정하므로 쿼리를 수정할 때 특히 주의할 것.

## 돈이 어디로 가는가 — `CashTransaction.referenceType` 기준

정산 집계(`SettlementRepository`)는 **화이트리스트 방식**이다. 명시적으로 넣은 것만 팀에 지급되고,
나머지는 전부 플랫폼(뛰장) 수익으로 남는다. 새 결제 항목을 추가할 때 여기에 넣을지 판단해야 한다.

| referenceType | 항목 | 정산 대상 | 귀속 |
|---|---|---|---|
| `MATCH` | 매치 참가비 | ✅ | 주최 팀 (`futsal_match.host_team_uid`) |
| `TEAM_JOIN_FEE` | 팀 가입비 | ✅ (2026-09 추가) | 해당 팀 (`reference_uid`가 곧 teamUid) |
| `LEAGUE` | 리그 참여비 | ❌ | **뛰장(본사)** — 리그는 본사가 운영하는 상품 |
| `GUEST` | 게스트 참가비 | ❌ | 뛰장 |
| `SPONSORSHIP` | 팀 광고비 | ✅ (2026-11-17 추가, **2026-11-01 이후 결제분만**) | 해당 팀 (`reference_uid`가 곧 teamUid). 그 이전 결제분은 소급 안 함 → 뛰장 수익 |
| `CHARGE_REFUND` / `EXPIRE` / `ADMIN` | 충전환불·소멸·관리자조정 | ❌ | 정산과 무관 |

`team_fee_payment`(월 회비)는 `CashTransaction`이 아니라 **자체 테이블 기준**으로 집계된다
(카드 정기결제라 캐시를 거치지 않음). 정산 대상이며 팀에 귀속.
단, **이니시스 테스트 MID(`INIBillTst`) 거래는 제외**(`SettlementRepository.EXCLUDE_TEST_BILLING`, 2026-10) —
테스트 모드 승인 건은 당일 자정 자동 취소돼 입금이 없는데 DB엔 PAID로 남아 정산액에 잡혔다.

> **리그는 팀에 정산되지 않는 게 맞다**(2026-09 확인). 리그 참여비는 `referenceType='LEAGUE'`로
> 기록되고 집계 쿼리는 `MATCH`만 보므로 자동으로 뛰장에 남는다. `LeagueMatch` 엔티티에는 fee 필드가
> 아예 없어서 리그 경기 단위 참가비도 존재하지 않는다(참가비는 리그 참여 시 1회).

## 정산 대상 4종과 유예 기간

| 항목 | 유예 | 이유 |
|---|---|---|
| 매치 참가비 | `settlement_config.days`일 경과 후 | 경기가 실제로 열렸는지 확인할 시간 (`fm.status='COMPLETED'` + `match_date` 기준). 신청 취소 환불은 음수로 상계 |
| 월 회비 | 없음 (즉시) | 구독 결제라 취소 여지가 적음 |
| 가입비 | 없음 (즉시) | 월 회비와 동일하게 맞춤 |
| 광고비 | 없음 (즉시) | 환불 경로 없음 (`CashService.sponsorTeam`) |

⚠️ 가입비·월 회비는 유예가 없는데 **환불 정책은 7일 청약철회**를 고지하고 있다(`refundPolicy.vue`).
자동 정산이 먼저 나가면 환불 시 회수가 번거로워진다. 유예를 두려면 **두 항목을 같이** 바꿀 것.

## 정산 수수료 (2026-11-17)

전액 지급하면 카드 결제 수수료·지급대행 건당 수수료를 회사가 떠안아 정산할수록 손해 → 정산서마다 수수료를 떼고 지급한다.

- 실지급액 = 총액(원장 합계) − floor(총액 × `fee_rate`%) − `transfer_fee`. 기본 **3.2% + 500원**(`settlement_config`, 관리자 정산 설정에서 변경).
- 수수료율은 **정산서 합계에 한 번만** 적용(건별 적용 시 버림 오차 누적). 계산은 `Settlement.feeOf` 하나로만.
- 정산서 생성 시 `gross_amount`·`fee_rate`·`fee_amount`·`transfer_fee`를 **스냅샷** — 설정을 바꿔도 이미 만든 정산서는 그대로.
- `settlement.total_amount` = **실지급액**. payreq 금액·송금결과 매칭(amtSupply)·사용내역(SETTLEMENT)은 전부 이 값.
  원장 합계는 `ledgerAmount()`(수수료 도입 전 정산서는 gross가 NULL → total_amount가 곧 원장 합계).
- 실지급액 ≤ 0인 소액은 정산서를 만들지 않고 **다음 달로 이월**(예외 → 롤백 → 원장 해제).
- `verifyAmount`가 원장 합계 = 총액, `isPayoutConsistent()`(수수료 재계산 일치)를 지급 전에 확인.
- 정산서가 없는 팀의 화면 값(관리자 월별 표·팀 운영자 월별 수입)은 **현재 설정 기준 예상값**.
- 팀 운영자 화면(`client teamMemberFee.vue`)은 총 수입·수수료·송금 수수료·(예상)지급액을 보여준다.

## 정산 원장 `settlement_item` (2026-10)

정산서 금액은 **원장에 담긴 결제 건의 합계로만** 정해진다. `UNIQUE(source_type, source_uid)`가 같은 결제 건이
두 정산서에 들어가는 것을 DB 레벨에서 막는다(로컬에서 중복 INSERT가 1062로 거부되는 것 확인).

- `source_type`: `CASH`(cash_transaction.uid) | `TEAM_FEE`(team_fee_payment.uid)
- 정산서 생성(`createSettlementInternal`) = 정산서 저장 → `insertItems`(INSERT…SELECT, 미정산 건만) → `sumItemsRaw`로 금액 확정.
  순액 0 이하이면 예외로 롤백(원장도 풀림).
- **귀속일(settleDate)**: 매치는 **경기일**, 월 회비·가입비는 결제일. 정산서 P는 "귀속일 < P 다음 달 1일인 미정산 건 전부"를 담는다
  → 늦게 정산 가능해진 건(완료 처리가 늦은 매치 등)은 **다음 정산서로 자동 이월**된다.
  - 2026-10 이전엔 매치도 결제월 기준이라, 9월 결제·10월 경기 참가비가 9월(경기 전)·10월(결제월 불일치) 정산
    어디에도 안 잡혀 **영영 정산되지 않았다.**
- **매치 신청 취소 환불은 음수 행으로 상계**(`MATCH_REFUND_SELECT`) — 이전엔 USE만 집계해서, 취소하고 돌려받은 참가비까지
  매치가 완료되면 팀에 지급됐다. 건수 집계는 양수(결제) 행만 센다.
- 끝난 달만 정산서를 만들 수 있다. 정산서 취소(`cancelSettlement`, PENDING/FAILED만)는 원장을 지워 다음 정산서에 다시 담기게 한다.
- `ALL_ITEMS`(정산 가능 조건 없음)는 이미 담긴 원장을 보여줄 때만, `SETTLEMENT_ITEMS`(조건 있음)는 새로 담을 때 쓴다.

## 지급 — KG이니시스 지급대행(AML) (2026-10)

`SettlementPayoutService` + `InicisPayoutClient`. 명세: manual.inicis.com/iniweb/opmall_aml.html — 팝업(결과코드·hash·샘플)은
본문이 아니라 `manual.inicis.com/assets/add-option.html`의 `#popup_103~110`에 있다.

| 전문 포인트 | 내용 (문서에서 직접 확인) |
|---|---|
| 헤더 | `X-API-KEY`(`inicis.payout.api-key`), `X-Request-ID`(UUID + "-" + KST yyyyMMddHHmmssSSS, 요청마다 고유 — 중복 시 EH06) |
| "ENC" 필드 | 암호화가 아니라 **UTF-8 Base64 인코딩** (nmBoss·nmRegist·noAcct·noTel·noEmail·bthDt) |
| userHash | HEX(SHA-256(yyyyMMdd + idMerchant + 계좌번호 평문 + X-API-KEY)) — 문서 예제값으로 재계산 일치 |
| 성공 코드 | upsert SA01/SA02, payreq SB01 · **SB05(고객확인이행 대상이지만 등록 성공)**, 삭제 SB03, 송금결과 SC01(SC02 = 데이터 없음), clPay `01` = 송금 성공 |
| 차수 | `clService=0` 익일지급만 사용(당일지급은 별도 계약). 지급일은 내일 이후 평일. 공휴일이면 EM13/EM14로 거절됨 |
| idMall | `TW` + team_payout_account.id 8자리 (송금결과·AML 조회 전문이 10byte라 10자로 맞춤). 한 번 등록하면 바꾸지 말 것 |

### 상태 흐름 (`Settlement.SettlementStatus`)

```
(정산서 없음) ─생성─▶ PENDING ─지급요청─▶ REQUESTING ─SB01/SB05─▶ REQUESTED ─clPay=01─▶ COMPLETED
                       ▲   │                  │ 응답 불명: 그대로 머묾        │ clPay≠01
                       │   └─수동 이체 완료───┼──────────────────────────────┼──────▶ COMPLETED
                       │                      └ E*** 거절 ─▶ FAILED ◀────────┘
                       └──── 지급 취소(DEL→SB03, 지급일 전) ── REQUESTED
FAILED ─재요청(다른 지급일)─▶ REQUESTING   /   PENDING·FAILED ─정산서 취소─▶ (삭제, 원장 해제)
```

### 지급 안전장치 — 돈이 나가는 경로라 바꿀 때 전부 유지할 것 (로컬 모의 서버로 각각 확인함)

1. **API 호출 전에 REQUESTING을 커밋**하고 호출은 트랜잭션 밖에서 한다 — 서버가 호출 중 죽어도 PENDING으로 남아 재요청되는 일이 없다.
2. 상태 전이는 조건부 UPDATE `transitionStatus` — 동시에 두 번 눌러도 이니시스 호출은 1번(병렬 요청으로 확인).
3. **응답을 못 받은 요청(UncertainResultException)은 REQUESTING에 머물고 자동 재시도하지 않는다.** 미접수 처리(`markRequestFailed`)는
   지급일 전이면 DEL을 보내 **SB03일 때만** FAILED로, 그 외엔 관리자가 이니시스에 직접 확인 후 `force=true`(화면에서 "미접수 확인" 입력).
   "송금결과에 안 보인다"만으로 FAILED 처리하지 말 것 — 지급일 전엔 접수된 건도 안 보일 수 있어 이중 지급된다.
4. 지급·수동 완료 전 `verifyAmount` — 정산서 총액 ≠ 원장 합계, 또는 수수료·실지급액 재계산 불일치면 중단.
5. 지급 진행 중(REQUESTING/REQUESTED)에는 수동 완료·정산서 취소·지급 계좌 변경·같은 팀 다른 정산서 지급을 막는다.
   같은 팀 지급을 하나씩만 허용하므로 송금결과 매칭 키(idMall + dtPay + 금액)가 겹치지 않는다. FAILED 재요청은 **다른 지급일**만 허용.
6. **정산서에 담긴 매치는 운영자가 취소할 수 없다**(`MatchService.cancelMatch`, 2026-11-17) — 취소된 매치의 환불은 상계되지 않으므로.
   매치 행 쓰기 잠금으로 정산서 생성과의 동시 실행도 막는다. 자세한 건 `api/match/CLAUDE.md`.
8. **잔액 부족은 결과로 안 남는다 (2026-11-23 확인).** 이니시스는 지급대행 잔액이 모자라도 payreq를 SB01로 받고, 지급일에
   송금만 안 한다 — 송금결과는 SC02(데이터 없음), 잔액대사도 SD02. 그래서:
   - 지급 요청 전 `checkBalance`: paycheck가 SD01이고 `totalAmt < 지급액`일 때만 막는다(SD02·조회 실패는 통과).
   - 동기화: 지급일이 **지난** REQUESTED 건에 결과가 없으면 `payoutResultMsg`만 "송금결과 없음"으로 표시(자동 FAILED 금지), `overdue` 집계.
   - 관리자 "미송금 처리" = `markRequestFailed`의 REQUESTED 분기(`markUnremitted`): 지급일 **다음 날부터**(10번 참고) + 송금결과 없음 + **항상 force**
     ("미송금 확인" 입력 — 이니시스에 그 건이 재시도 없이 종료됐음을 확인한 경우만). FAILED 후 다른 지급일로 재요청.
9. **정산서 취소는 행 잠금(`findByUidForUpdate`)으로 읽고 상태를 확인한다**(2026-12-01) — 일반 조회였을 땐 확인~삭제 사이에
   지급 요청이 REQUESTING으로 바꿔 이니시스에 접수시켜도 정산서·원장이 지워져, 돈은 나가고 원장은 풀려 다음 달에 또 담겼다.
10. **지급일 당일에는 미송금(REQUESTED)·미접수(REQUESTING) 실패 처리 불가**(2026-12-01) — 당일 오후에 송금될 수 있는데,
   오전에 FAILED로 돌려 다른 날로 재요청하면 `checkPreviousAttempt`에도 안 보여 이중 지급된다. 다음 날부터 가능(관리자 화면도 지급일 다음 날부터 버튼 노출).
11. **지급 요청 응답 반영은 조건부 UPDATE**(`transitionIfRequest`: 그 requestId가 아직 REQUESTING일 때만, 2026-12-01). 예전엔 open-in-view로
   캐시된 옛 객체를 보고 save해서, 그 사이 바뀐 FAILED·재요청 상태를 늦은 응답이 덮어쓸 수 있었다. 실패 처리 뒤 늦게 온 응답이 "접수"면
   `payoutResultMsg`에 `⚠️ 실패 처리 뒤…` 표시 → `checkPreviousAttempt`가 재요청·수동 이체를 막는다(정산서 취소·재생성으로만 진행).
13. **FAILED 정산서 취소도 이전 요청 송금 여부를 확인**(`checkNotRemitted`, 2026-12-03) — 취소하면 원장이 풀려 다음 정산서로 같은 돈이 또 나가므로
   재요청·수동 완료와 같은 위험이다. 확인은 행 잠금(첫 조회) 뒤에 한다.
12. 미접수 처리(REQUESTING → FAILED)는 **요청 후 3분이 지나야** 가능 — 이니시스 호출이 아직 진행 중일 수 있어서.
7. 정산 API(`/api/admin/settlement/**`)는 `ROLE_ADMIN` 토큰 필수 (`ResourceServerConfig`) — 그 외 `/api/admin/**`는 여전히 permitAll(TODO 참고).

### 운영자 본인 등록 (2026-11-20)

앱 팀 설정의 "환불 계좌" 메뉴를 **"지급 계좌"** 로 바꿨다. 운영자가 직접 등록하면 관리자 등록과 같은 `savePayoutAccount`로
이니시스 서브몰까지 바로 등록된다(관리자 화면에서도 여전히 수정 가능).

- 권한: `team.ownerUid == userUid`만 (`requireOwner`). 컨트롤러는 `TeamPayoutAccountController`.
- 대표자 = 운영자 프로필 실명(`User.actualName`, 없으면 예금주). **예금주는 운영자와 달라도 된다**(2026-11-20 사용자 결정) —
  앱이 다르면 "이 계좌로 송금된다" 확인 창을 띄우고, 서버는 로그만 남긴다. 다른 명의는 이니시스 AML 고객확인 대상이 될 수 있음.
  상호명은 팀명, 사업자번호 없음. **실제 예금주 성명 대조(계좌성명조회)는 하지 않는다** — TODO 참고.
- 저장 후 `Team.refundBankName/refundBankAccount`도 같은 계좌로 덮어쓴다(은행명은 `BANKS` 코드표 이름). 팀 생성 때 받는 계좌가 이 필드이며,
  처음 등록 시 앱이 이 값으로 은행·계좌번호를 미리 채운다.
- 은행코드표 `BANKS`(코드→이름)는 백엔드·관리자(`settlement/index.vue`)·앱(`client/src/utils/banks.ts`) 세 곳에 같은 목록 — 바꿀 때 같이.

### 자동화

- `runAutoMonthlySettle` (매일 02:00 KST): 오늘이 `auto_settle_day`면 전월 `runMonthlyBatch` — 팀별 별도 트랜잭션으로 정산서 생성,
  `auto_payout_enabled`면 서브몰 REGISTERED 팀은 지급 요청까지. 미등록 팀은 PENDING으로 남는다.
- `scheduledSync` (매일 9·12·15·18시 KST): 지급일이 지난 REQUESTED/REQUESTING 건을 송금결과와 대조해 COMPLETED/FAILED 반영.
  팀 운영자 알림은 COMPLETED가 될 때만(`notifyCompleted`).
- COMPLETED가 되는 순간(수동 완료·송금결과 동기화 성공 둘 다) 운영자 사용내역에 `CashTransaction(type=SETTLEMENT)` 기록
  (`SettlementPayoutService.recordPayout` → `CashService.recordSettlementPayout`, 상태 전이와 같은 트랜잭션, 정산서 uid 기준 멱등).
  잔액은 변하지 않는 기록성 행 — 자세한 건 `api/cash/CLAUDE.md`.
- `auto_settle_day` 기본값 **10일** — 이니시스 가맹점 정산금 입금일이 매월 8일. 정산 대기 일수가 실행일보다 길면 전월 말 경기는 다음 달로 이월된다.

## 주요 서비스 메서드

| 메서드 | 설명 |
|--------|------|
| `SettlementService.getMonthlySummary` | 정산서 있는 팀은 원장 기준, 없는 팀은 "지금 만들면 담길 건" 기준 집계 + 지급 계좌 상태 |
| `getModalItems` | 정산서 있으면 원장(`getSettledItemsRaw`), 없으면 미정산(`getUnsettledItemsRaw`) |
| `getDetailItems` / `getItemStats` | 건별 탭 (결제일 기준, 환불은 음수 행). 정렬은 `orderBy` — Pageable sort 금지(네이티브 쿼리 깨짐) |
| `createSettlement` / `cancelSettlement` | 정산서 생성(원장 담기) / 취소(원장 해제) |
| `completeSettlement` | 수동 이체 완료 기록(PENDING/FAILED만) + 사용내역(SETTLEMENT) + 알림 |
| `runMonthlyBatch` | 월 일괄 생성(+지급 요청) — 관리자 버튼(`POST /batch`)과 자동 배치가 같이 씀 |
| `SettlementPayoutService.savePayoutAccount` | 지급 계좌 저장 + 서브몰 INS/UPD (INS가 EM04면 UPD로 재시도) |
| `getOwnerPayoutAccount` / `saveOwnerPayoutAccount` | 팀 운영자 본인 등록(앱 팀 설정 > 지급 계좌, `GET/PUT /api/team/{teamUid}/payout-account`). 아래 "운영자 본인 등록" 참고 |
| `requestPayout` / `cancelPayout` / `markRequestFailed` | 지급 요청 / 지급일 전 취소 / 응답 불명 건 정리 |
| `syncPayoutResults` / `getBalance` / `getAmlStatus` | 송금결과 대조 / 지급대행 잔액 / 서브몰 AML 심사 상태 |

## 쿼리 수정 시 검증 방법 (2026-09 실제로 쓴 방법)

네이티브 쿼리 UNION이라 컴파일로는 아무것도 못 잡는다. **개발 DB에서 직접 돌려볼 것**:

1. 변경 전 집계값을 기록 (팀별 `SUM`, `COUNT`)
2. 검증용 `cash_transaction`을 한 건 넣고 다시 집계 → **델타가 정확히 그 금액만큼인지**
3. 정산되면 안 되는 referenceType(`LEAGUE`/`GUEST`, 2026-11-01 이전 `SPONSORSHIP`)을 **`reference_uid`에 팀 uid를
   그대로 넣어** 투입 → 팀 집계가 **전혀 변하지 않는지**(새지 않는지)
4. 테스트 데이터 삭제 후 원래 값으로 돌아오는지 확인

`cash_transaction.wallet_uid`에 FK가 걸려 있으므로 실제 지갑 uid를 써야 INSERT가 된다.

**지급 흐름 전체(모의 이니시스 서버 + 시드 데이터 + 관리자 화면)는 `backend/tools/inicis-payout-mock/README.md`** 참고.

## 미완성 기능 (TODO)

- [x] `auto_settle_day` 기본값을 1일 → 10일로 조정(이니시스 입금일 8일 이후). 2026-09 완료.
- [ ] 게스트 참가비(`GUEST`)가 정산에서 빠져 있음 — 게스트는 팀 모집에 참여하며 돈을 내는데 그 돈이
  팀에 가지 않는다. 매치 참가비는 팀에 가므로 **의도한 차이인지 확인 필요**.

## 미완성 기능 (TODO) — 이니시스 지급대행(AML)

- [x] 지급대행 API 연동(upsert/payreq/payresult/paycheck/amlstatus) + 관리자 화면 — 2026-10-30. 모의 서버로만 검증, **실 API 미검증**
- [x] `inicis.payout.api-key` 발급·설정 — 2026-11-17 application.yml에 반영 (MID는 일반결제 mid 그대로 사용 중 — 지급대행 계약 MID가 다르면 `inicis.payout.mid` 지정)
- [ ] 서버 OUTBOUND 방화벽(118.129.210.143, 183.109.71.186:443) 확인 + 실 API 첫 호출(잔액 조회) 검증
- [ ] 첫 실지급 때 확인할 것 (문서에 명시 안 됨):
  - GET 조회 API 파라미터 위치 — 지금은 쿼리스트링+JSON 본문 둘 다 보냄. EB01이면 여기
  - `amtSupply`를 문자열로 보냄 — EB02(유효성)면 숫자로
  - 메인몰(clId=1) 등록이 필요한지 — "메인몰은 MID당 1개만"(EM03) 문구로 보아 필요할 수 있음
  - 스테이징은 계약담당자 문의 (스테이징은 등록상태·지급내역·자금현황 조회 불가)
- [ ] 월 회비는 **정기결제 MID(MOI8046973)** 로 결제된다. 지급대행이 일반결제 MID에만 계약돼 있으면 월 회비 정산분은 지급대행
      잔액에 없을 수 있다 — 계약 MID 확인 필요(`inicis.payout.mid`)
- [x] 정산 수수료 고지 — 2026-11-17. 이용약관 제7조(`terms.vue`)·서비스 안내(`serviceInfo.vue`)·월별 수입(`teamMemberFee.vue`)이
      공개 API `GET /api/settlement/fee-policy`(비로그인, `SettlementPolicyController`)로 **현재 설정값을 표시** — 숫자 하드코딩 금지(`client/src/utils/feePolicy.ts`).
      약관 시행일·기존 운영자 사전 공지(불리한 변경 30일 전, 약관 제3조)는 미정
- [ ] 가입비·월 회비 7일 청약철회 환불 시, 이미 지급된 정산분 회수 로직 없음 (지금은 환불 경로 자체가 없음)
- [ ] `/api/admin/**` 나머지 경로가 permitAll — 정산만 잠갔다. 앱(client)이 `/admin/faq`, `/admin/notice`를 비로그인 조회하므로
      전체를 잠그려면 그 두 경로를 공개 경로로 분리해야 함
- [ ] 운영자 지급 계좌 등록 시 계좌성명조회(manual.inicis.com/iniweb/acct.php)로 입력한 예금주가 실제 계좌 명의와 같은지 대조 — 지금은 입력값만 믿는다 (2026-11-20)
- [ ] 승인/정산대사(manual.inicis.com/iniweb/urlsvc.html) — 이니시스 승인·정산 데이터와 `CashTransaction` 대조용. 별도 신청 + 공인 IP 등록 필요.
