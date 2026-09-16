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

## 주요 서비스 메서드 (`SettlementService`)

| 메서드 | 설명 |
|--------|------|
| `getMonthlySummary` | 월별 팀별 집계 (정산 대상 3종 합산) |
| `getModalItemsRaw` / `getDetailItemsRaw` | 건별 내역. 매치가 아닌 항목은 `stadiumName` 자리에 항목명('월 회비'/'가입비')을 넣어 구분 |
| `createSettlement` / `completeSettlement` | 정산 생성·완료(Toss 페이아웃 또는 수동) |
| `runAutoMonthlySettle` | 매일 02:00 월별 자동 정산 |

## 쿼리 수정 시 검증 방법 (2026-09 실제로 쓴 방법)

네이티브 쿼리 UNION이라 컴파일로는 아무것도 못 잡는다. **개발 DB에서 직접 돌려볼 것**:

1. 변경 전 집계값을 기록 (팀별 `SUM`, `COUNT`)
2. 검증용 `cash_transaction`을 한 건 넣고 다시 집계 → **델타가 정확히 그 금액만큼인지**
3. 정산되면 안 되는 referenceType(`LEAGUE`/`GUEST`/`SPONSORSHIP`)을 **`reference_uid`에 팀 uid를
   그대로 넣어** 투입 → 팀 집계가 **전혀 변하지 않는지**(새지 않는지)
4. 테스트 데이터 삭제 후 원래 값으로 돌아오는지 확인

`cash_transaction.wallet_uid`에 FK가 걸려 있으므로 실제 지갑 uid를 써야 INSERT가 된다.

## 미완성 기능 (TODO)

- [ ] `settlement_config.auto_settle_day` 기본값이 1일인데 이니시스 정산금 입금은 8일 — 본사 계좌에
  돈이 들어오기 전에 팀 지급이 나갈 수 있음. 8일 이후로 옮기는 것을 검토할 것.
- [ ] 게스트 참가비(`GUEST`)가 정산에서 빠져 있음 — 게스트는 팀 모집에 참여하며 돈을 내는데 그 돈이
  팀에 가지 않는다. 매치 참가비는 팀에 가므로 **의도한 차이인지 확인 필요**.
