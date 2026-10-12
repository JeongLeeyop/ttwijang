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
| `SPONSORSHIP` | 팀 광고비 | ❌ | 뛰장 |
| `CHARGE_REFUND` / `EXPIRE` / `ADMIN` | 충전환불·소멸·관리자조정 | ❌ | 정산과 무관 |

`team_fee_payment`(월 회비)는 `CashTransaction`이 아니라 **자체 테이블 기준**으로 집계된다
(카드 정기결제라 캐시를 거치지 않음). 정산 대상이며 팀에 귀속.
단, **이니시스 테스트 MID(`INIBillTst`) 거래는 제외**(`SettlementRepository.EXCLUDE_TEST_BILLING`, 2026-10) —
테스트 모드 승인 건은 당일 자정 자동 취소돼 입금이 없는데 DB엔 PAID로 남아 정산액에 잡혔다.

> **리그는 팀에 정산되지 않는 게 맞다**(2026-09 확인). 리그 참여비는 `referenceType='LEAGUE'`로
> 기록되고 집계 쿼리는 `MATCH`만 보므로 자동으로 뛰장에 남는다. `LeagueMatch` 엔티티에는 fee 필드가
> 아예 없어서 리그 경기 단위 참가비도 존재하지 않는다(참가비는 리그 참여 시 1회).

## 정산 대상 3종과 유예 기간

| 항목 | 유예 | 이유 |
|---|---|---|
| 매치 참가비 | `settlement_config.days`일 경과 후 | 경기가 실제로 열렸는지 확인할 시간 (`fm.status='COMPLETED'` + `match_date` 기준) |
| 월 회비 | 없음 (즉시) | 구독 결제라 취소 여지가 적음 |
| 가입비 | 없음 (즉시) | 월 회비와 동일하게 맞춤 |

⚠️ 가입비·월 회비는 유예가 없는데 **환불 정책은 7일 청약철회**를 고지하고 있다(`refundPolicy.vue`).
자동 정산이 먼저 나가면 환불 시 회수가 번거로워진다. 유예를 두려면 **두 항목을 같이** 바꿀 것.

## 지급은 수동 이체다 (2026-09)

**이 시스템은 돈을 보내지 않는다.** 관리자가 은행에서 직접 이체한 뒤 "정산 완료 처리"를 눌러
기록만 남긴다.

2026-09 이전에는 Toss 페이아웃 API(`/v1/payouts`)로 자동 이체까지 했으나 제거함:
- ~~KG이니시스는 지급대행을 제공하지 않는다~~ → **정정(2026-09-30): 이니시스도 "지급대행(AML)"
  부가서비스가 있다** (manual.inicis.com/iniweb/opmall_aml.html). 다만 **기본 PG 계약에 포함되지 않는
  별도 신청 서비스**(1588-4954 또는 영업담당자)이고, 가맹점관리자에서 X-API-KEY를 발급받아야 함.
  구버전(opmall.html)은 신규 신청 종료. 아래 TODO 참고.
- Toss 페이아웃은 Enterprise 계약이 필요했고, `toss.secret-key`가 테스트 키라 실제로 동작한 적도 없음.

`settlement_config.auto_settle_enabled`(옛 `use_toss_payout`)는 이제 **정산서 자동 생성** 플래그다 —
ON이면 매월 `auto_settle_day`일 02:00에 전월 정산서를 `PENDING`으로 만들어 관리자 작업 목록을
준비한다. ⚠️ **배치가 COMPLETED로 찍으면 안 된다** — 돈을 보내지도 않고 완료로 찍으면 지급된 적
없는 정산이 완료로 남는다. 팀 운영자 알림도 실제 이체가 끝난 `completeSettlement`에서만 발송한다.

`auto_settle_day` 기본값은 **10일** — 이니시스 가맹점 정산금 입금일이 매월 8일이라, 그 전에 팀 지급
작업이 뜨면 본사 계좌에 이체할 재원이 없다.

## 주요 서비스 메서드 (`SettlementService`)

| 메서드 | 설명 |
|--------|------|
| `getMonthlySummary` | 월별 팀별 집계 (정산 대상 3종 합산) |
| `getModalItemsRaw` / `getDetailItemsRaw` | 건별 내역. 각 행에 구분 `itemType`(MATCH/MONTHLY_FEE/JOIN_FEE). 건별 탭은 구분 필터 + `orderBy`(DATE_DESC/DATE_ASC/AMOUNT_DESC/AMOUNT_ASC) |
| `getItemStats` | 건별 탭 상단 구분별 건수·금액 통계 (`GET /admin/settlement/items/stats`) |

정산 대상 UNION은 `SettlementRepository.SETTLEMENT_ITEMS` 한 곳에만 있다(2026-10 통합) — 새 정산 항목은
여기에 `itemType`과 함께 추가하고, 월별 집계의 구분별 SUM 컬럼과 admin 화면 `ITEM_TYPES`도 같이 맞출 것.
⚠️ 정렬을 Pageable `sort`로 받지 말 것 — 네이티브 쿼리에 엔티티 속성명 ORDER BY가 붙어 SQL이 깨진다.
| `createSettlement` | 정산서 생성(PENDING) |
| `completeSettlement` | 관리자가 이체를 마친 뒤 완료로 기록 + 팀 운영자 알림 |
| `runAutoMonthlySettle` | 매일 02:00 — 전월 정산서를 PENDING으로 생성만 함(이체·완료 안 함) |

## 쿼리 수정 시 검증 방법 (2026-09 실제로 쓴 방법)

네이티브 쿼리 UNION이라 컴파일로는 아무것도 못 잡는다. **개발 DB에서 직접 돌려볼 것**:

1. 변경 전 집계값을 기록 (팀별 `SUM`, `COUNT`)
2. 검증용 `cash_transaction`을 한 건 넣고 다시 집계 → **델타가 정확히 그 금액만큼인지**
3. 정산되면 안 되는 referenceType(`LEAGUE`/`GUEST`/`SPONSORSHIP`)을 **`reference_uid`에 팀 uid를
   그대로 넣어** 투입 → 팀 집계가 **전혀 변하지 않는지**(새지 않는지)
4. 테스트 데이터 삭제 후 원래 값으로 돌아오는지 확인

`cash_transaction.wallet_uid`에 FK가 걸려 있으므로 실제 지갑 uid를 써야 INSERT가 된다.

## 미완성 기능 (TODO)

- [x] `auto_settle_day` 기본값을 1일 → 10일로 조정(이니시스 입금일 8일 이후). 2026-09 완료.
- [ ] 게스트 참가비(`GUEST`)가 정산에서 빠져 있음 — 게스트는 팀 모집에 참여하며 돈을 내는데 그 돈이
  팀에 가지 않는다. 매치 참가비는 팀에 가므로 **의도한 차이인지 확인 필요**.

## 미완성 기능 (TODO) — 이니시스 지급대행(AML) 연동

- [ ] 이니시스 지급대행 부가서비스 계약 여부 확인 — 가맹점관리자 ▶ 상점정보 ▶ 계약정보 ▶ KEY 정보 ▶
      부가서비스 연동 KEY 정보 ▶ 지급대행 서비스 ▶ [조회] 버튼이 없으면 미계약(계약담당자 문의)
- [ ] 계약 후 연동 순서 (base: `https://apiwi.inicis.com/rest/api/openmall/`, 헤더 `X-API-KEY`, `X-Request-ID`)
  1. `upsert` — 팀(서브몰) 정보·계좌 등록. 예금주명/계좌/전화/이메일/생년월일은 암호화 대상,
     `userHash` = SHA-256(오늘날짜 + MID + 계좌번호 + API KEY)
  2. `payreq` — 지급 요청(지급일자/금액/차수) → `completeSettlement` 수동 이체 대체
  3. 송금결과·잔액대사 조회로 실제 지급 성공 확인 후 COMPLETED 처리
- [ ] 승인/정산대사(manual.inicis.com/iniweb/urlsvc.html) — 이니시스 승인·정산 데이터와 `CashTransaction`
      대조용. 이것도 별도 신청 + 공인 IP 등록 필요. 대사는 "돈을 보내는" 기능이 아니라 검증용.

