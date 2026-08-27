# Cash 도메인

## 비즈니스 규칙

- BR-01: 캐시 충전 1회 최대 50,000원 (`CashDto.ChargeRequest.amount` `@Max(50000)`) — KG이니시스 포인트충전 심사 조건("충전금액은 최대 5만원까지만 노출")에 맞춘 제한. 프론트(`cashCharge.vue`)와 백엔드 양쪽에 적용됨(프론트만 막으면 API 직접 호출로 우회 가능).
- BR-02: 캐시 충전 환불은 **충전일로부터 7일 이내 + 미사용(잔액 범위 내)** 건에 한해, **원 결제수단(PG)으로만** 환불 (`CashService.refundCharge`). "현금환급"이 아니라 PG 결제취소 API를 실제로 호출해 카드/결제수단으로 되돌려주는 구조 — PG 심사 조건("충전된 포인트를 현금으로 환급하는 방식은 입점불가") 대응.
- BR-03: 팀 "후원(스폰서십)"은 화면/응답 문구상 **"광고"**로 표기 (2026-08). 실제로는 결제하면 팀 페이지 후원(광고)내역 탭에 이름·금액·메시지가 노출되는 대가성 구조라 광고 상품으로 재정의함 — PG 심사 조건("후원/기부금은 홈택스 기부금단체 등록 안 되면 입점불가") 대응. **Java 식별자(`SponsorshipType`, `sponsorTeam()`, `TeamSponsorship` 등)와 Swagger `@Schema` 설명은 그대로 "후원" 유지** — 사용자에게 보이는 문구(에러 메시지, `CashTransaction.description`, 프론트 화면)만 "광고"로 바꿈. 새로 사용자 노출 문구를 추가할 때는 "후원"이 아니라 "광고"를 써야 함.
- BR-04: `sponsorTeam()` 결제 시 누적 후원(광고) 금액이 관리자 설정 구단주 기준금액(`SponsorSetting.ownerAmount`) 이상이고 아직 구단주가 없으면 자동으로 구단주(`Team.sponsorOwnerUid`) 등록.
- BR-05: `sponsorTeam()` 요청에 `bannerImageUrl`(선택)을 첨부하면 `SponsorService.appendSponsorBannerImage()`가 팀의 `TeamSponsorBanner`에 이미지를 자동으로 추가(최대 20장, 초과 시 오래된 것부터 제거). 관리자가 이미 등록한 배너 `description`은 덮어쓰지 않음 — 결제(광고비)와 실제 배너 노출이 연결되어 있어야 "광고" 상품으로서의 대가성이 성립함(2026-08).

## 관련 엔티티

- `CashWallet` — 사용자별 지갑 (balance, totalCharged, totalUsed)
- `CashTransaction` — 거래 내역 (CHARGE/USE/REFUND/EARN/CANCEL/TEAM_FEE). `paymentUid`에 PG 결제키(이니시스 `P_APPL_TID` 승인거래번호) 저장 — 환불 시 이 값을 `tid`로 PG 취소 API 호출.
  - **`TEAM_FEE`는 예외적으로 지갑 잔액과 무관한 기록성 엔트리** — 팀 월회비 정기결제는 카드로 직접
    청구되고 캐시 지갑을 거치지 않음. `amount`는 청구 금액(항상 양수) 표시용이고 `balanceAfter`는
    변동 없이 현재 잔액 그대로 기록됨(`CashService.recordTeamFeePayment()`). 이 타입만 다른 타입과
    달리 실제 잔액 증감을 나타내지 않으므로, 잔액 계산 로직에서 `TEAM_FEE`를 합산하면 안 됨.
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

## 미완성 기능 (TODO)

- [ ] 포인트 유효기간(1년) 소멸 로직 — 미착수. PG 조건상 "1년 이상 사용 가능하면 입점불가"라 필요. 설계 방향(마지막 사용일 기준 + 만료 전 자동환불 + 버퍼기간)은 논의됨, PG의 실제 결제취소 가능 기간 확인 후 착수 예정.
