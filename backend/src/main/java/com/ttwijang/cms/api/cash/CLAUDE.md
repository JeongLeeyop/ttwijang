# Cash 도메인

## 비즈니스 규칙

- BR-01: 캐시 충전 1회 최대 50,000원 (`CashDto.ChargeRequest.amount` `@Max(50000)`) — KG이니시스 포인트충전 심사 조건("충전금액은 최대 5만원까지만 노출")에 맞춘 제한. 프론트(`cashCharge.vue`)와 백엔드 양쪽에 적용됨(프론트만 막으면 API 직접 호출로 우회 가능).
- BR-02: 캐시 충전 환불은 **충전일로부터 7일 이내 + 그 충전 건(lot)을 쓰지 않은 경우**(`remainingAmount ≥ amount`)에 한해,
  환불액만큼 그 lot에서 차감한다(2026-11-17). ⚠️ 예전엔 지갑 잔액만 봐서, 충전 A·B 후 A를 쓰고 A를 카드 환불받아도 B lot이 그대로 남아
  카드로 돌려준 돈이 팀 정산금으로도 나갔다(회사 적자). 앱 환불 화면은 서버가 내려주는 `refundable`로만 목록을 만든다(`isRefundableCharge`와 같은 규칙).
  매치 취소 환급이 다른 lot으로 복원되면(`restoreToLot`) 실제로 안 쓴 충전 건도 환불 불가가 될 수 있다 — 회사 손실은 없고 사용자 불편만 있음.
  원래 조건: **원 결제수단(PG)으로만** 환불 (`CashService.refundCharge`). "현금환급"이 아니라 PG 결제취소 API를 실제로 호출해 카드/결제수단으로 되돌려주는 구조 — PG 심사 조건("충전된 포인트를 현금으로 환급하는 방식은 입점불가") 대응.
- BR-03: 팀 "후원(스폰서십)"은 화면/응답 문구상 **"광고"**로 표기 (2026-08). 실제로는 결제하면 팀 페이지 후원(광고)내역 탭에 이름·금액·메시지가 노출되는 대가성 구조라 광고 상품으로 재정의함 — PG 심사 조건("후원/기부금은 홈택스 기부금단체 등록 안 되면 입점불가") 대응. **Java 식별자(`SponsorshipType`, `sponsorTeam()`, `TeamSponsorship` 등)와 Swagger `@Schema` 설명은 그대로 "후원" 유지** — 사용자에게 보이는 문구(에러 메시지, `CashTransaction.description`, 프론트 화면)만 "광고"로 바꿈. 새로 사용자 노출 문구를 추가할 때는 "후원"이 아니라 "광고"를 써야 함.
- BR-04: `sponsorTeam()` 결제 시 누적 후원(광고) 금액이 관리자 설정 구단주 기준금액(`SponsorSetting.ownerAmount`) 이상이고 아직 구단주가 없으면 자동으로 구단주(`Team.sponsorOwnerUid`) 등록.
- BR-05: `sponsorTeam()` 요청에 `bannerImageUrl`(선택)을 첨부하면 `SponsorService.appendSponsorBannerImage()`가 팀의 `TeamSponsorBanner`에 이미지를 자동으로 추가(최대 20장, 초과 시 오래된 것부터 제거). 관리자가 이미 등록한 배너 `description`은 덮어쓰지 않음 — 결제(광고비)와 실제 배너 노출이 연결되어 있어야 "광고" 상품으로서의 대가성이 성립함(2026-08).

## 관련 엔티티

- `CashWallet` — 사용자별 지갑 (balance, totalCharged, totalUsed)
- `CashTransaction` — 거래 내역 (CHARGE/USE/REFUND/EARN/CANCEL/TEAM_FEE/SETTLEMENT). `paymentUid`에 PG 결제키(이니시스 `P_APPL_TID` 승인거래번호) 저장 — 환불 시 이 값을 `tid`로 PG 취소 API 호출.
  - **`TEAM_FEE`(월회비)는 예외적으로 지갑 잔액과 무관한 기록성 엔트리** — 월회비는 카드 정기결제로
    직접 청구되고 캐시 지갑을 거치지 않음. `amount`는 청구 금액(항상 양수) 표시용이고
    `balanceAfter`는 변동 없이 현재 잔액 그대로 기록됨(`CashService.recordTeamFeePayment()`).
    이 타입만 실제 잔액 증감을 나타내지 않으므로, 잔액 계산 로직에서 합산하면 안 됨.
  - **`SETTLEMENT`(팀 정산금 지급, 2026-10)도 기록성 엔트리** — 정산금은 이니시스 지급대행/계좌이체로
    팀 운영자 은행 계좌에 직접 나가고 캐시 지갑을 거치지 않음. 운영자 사용내역에 "받은 정산금"을 보여주기 위한 행.
    `referenceType='SETTLEMENT'`, `referenceUid=settlement.uid`, `paymentUid=payoutRequestId`(이니시스 지급 요청 ID, 수동이면 null).
    `CashService.recordSettlementPayout()` — 같은 정산서로 이미 행이 있으면 건너뜀(멱등). 정산서가 COMPLETED가 되는
    두 경로(수동 완료·송금결과 동기화 성공)에서만 호출. TEAM_FEE와 마찬가지로 잔액 합산 금지.
  - `TEAM_JOIN_FEE` 타입은 **레거시** — 가입비는 2026-09부터 캐시 차감이라 일반 `USE`
    (referenceType=`TEAM_JOIN_FEE`)로 기록된다. 이 타입으로는 새 거래가 생기지 않음.
- `TeamSponsorship` — 팀 후원(광고) 기록. `sponsorshipType`: OWNER/REGULAR/ONE_TIME

## PG 연동 의존성

`CashService`는 결제 취소(환불)를 위해 `PaymentGatewayClient` 인터페이스(`api.payment.service`)에 의존. 현재 구현체는 KG이니시스(`InicisApiClient`). 자세한 내용은 `api/payment/CLAUDE.md` 참고.

## 주요 서비스 메서드

| 메서드 | 설명 |
|--------|------|
| `charge` | 캐시 충전 (PG 결제 승인 성공 후 `PaymentGatewayService.confirmPayment()`가 호출) |
| `refundCharge` | 캐시 충전 환불 — 본인 소유/CHARGE 타입/7일 이내/미환불/잔액 범위 검증 후 PG 결제취소 + 지갑 차감 |
| `use` | 캐시 사용 (매치/리그 참가비, 후원(광고) 결제 시 차감) |
| `sponsorTeam` | 팀 후원(광고) — 누적 금액이 기준 이상이면 자동 구단주 등록 |
| `recordTeamFeePayment` | 팀 월회비 정기결제 기록(`TeamFeeBillingService`에서 호출) — 지갑 잔액 변동 없는 기록성 엔트리 |

## 캐시 유효기간 / 소멸 (2026-09)

PG 입점 조건: **"포인트충전 소진기한은 결제한 시점부터 1년 이내이며, 1년 이상 사용 가능한 경우 입점불가"**

### 소멸 단위는 지갑이 아니라 "충전 건(lot)"

⚠️ 지갑 단위로 최종 활동일마다 소멸일을 갱신하는 방식은 **조건 위반**임 — 계속 이용하는 사용자의
포인트가 무기한 연장되어 "1년 이상 사용 가능"에 해당하게 됨. (2026-09 실제로 그렇게 잘못 구현했다가
정정한 이력이 있으니 다시 그 방향으로 바꾸지 말 것.)

- 충전/적립 건(`CashTransaction`의 `CHARGE`/`EARN` row)이 각각 소멸 관리 단위(lot)이며,
  `remainingAmount`(잔여) / `expireDate`(소멸일) / `expireNoticeSent`(알림 여부)를 가짐.
- `expireDate`는 **그 건의 충전일 + `cash.validity-months`(1년)** 로 고정 — 이후 사용해도 연장 안 됨.
- 사용 시 `CashService.consumeLots()`가 **소멸 임박순(FIFO)** 으로 차감.
- **잔액 검증은 `wallet.getBalance()`가 아니라 `usableBalance()`로** 해야 함. 소멸일이 지났지만 아직
  배치가 처리하지 않은 금액을 쓰지 못하게 막기 위함(배치는 하루 한 번만 돎).
- 환급(`refund()`, 매치 취소 등)은 새 lot을 만들지 않고 `restoreToLot()`으로 **기존 건에 복원** —
  새로 만들면 소멸일이 뒤로 밀려 조건을 우회할 수 있음.
- 만료 시 **환불 없이 소멸**(사용자 확정 정책). `CashExpiryService`가 매일 04:00에 알림 발송 + 소멸 처리하고
  `CashTransaction`에 `EXPIRE` 타입으로 기록을 남김. 배치 시각이 04:00인 건 정산(02:00)·팀 회비 청구(03:00)
  뒤에 돌려서 그날 잔액이 변동된 지갑이 소멸 대상으로 잡히지 않게 하기 위함.
- ⚠️ **유효기간을 바꾸면 안내 페이지 문구도 같이 고쳐야 함** — `client/src/views/serviceInfo.vue`(2. 서비스
  제공기간), `refundPolicy.vue`(1. 캐시 충전 환불)에 "결제일로부터 1년"이 명시돼 있음. 코드와 고지 내용이
  어긋나면 허위표시가 됨.

- **회원 탈퇴 시 잔여 캐시 전액 소멸**(`CashService.forfeitOnWithdraw`) — 남은 lot을 모두 0으로 만들고
  `EXPIRE`(referenceType=`WITHDRAW`, description "회원 탈퇴로 소멸") 1건 기록. 환불 없음, 탈퇴 모달에서 동의받음.
- 관리자 조회: `GET /api/admin/cash/expired`(`CashExpiryService.getExpiredLogs`) → 어드민 "유저 관리 >
  캐시 소멸 내역" 화면(`admin/src/views/user/cashExpired.vue`). 원 충전 건은 삭제하지 않고
  `remainingAmount=0`으로만 만들어 두므로, EXPIRE row의 `referenceUid`로 원 건을 역추적할 수 있음.

### 불변식

`wallet.balance` == 활성 lot들의 `remainingAmount` 합계. 잔액을 건드리는 코드를 추가할 때 lot도 같이
갱신하지 않으면 이 불변식이 깨져 사용 가능 금액과 표시 잔액이 어긋남(`consumeLots`가 경고 로그를 남김).

## 미완성 기능 (TODO)

- (없음)
