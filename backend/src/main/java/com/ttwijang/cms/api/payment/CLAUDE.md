# Payment 도메인

## PG 전환 진행 중 (Toss → KG이니시스, 2026-08)

현재 실제 연동은 Toss Payments로 되어 있지만, **계약을 KG이니시스로 전환 중**입니다.
PG사 이름에 코드가 묶이지 않도록 서비스 레이어를 인터페이스로 분리해뒀습니다 — 이니시스
연동 자료(MID/signKey/API 문서)를 받으면 새 구현체를 추가하고 Toss 구현체를 제거하면 됨
(두 PG를 동시에 지원할 필요는 없음 — 항상 하나만 활성).

| 인터페이스 | 역할 | 현재 구현체 |
|-----------|------|-------------|
| `PaymentGatewayService.confirmPayment()` | 결제 승인 처리 (콜백 → PG 승인 API 호출 → 캐시 충전) | `TossPaymentServiceImpl` |
| `PaymentGatewayClient.cancelPayment()` | 결제 취소(환불) — `CashService.refundCharge()`가 이 인터페이스로 의존 | `TossApiClient` |

**주의**: `PaymentController.success()`(결제 성공 콜백, `GET /api/client/payment/success?paymentKey=&orderId=&amount=`)는
Toss의 리다이렉트 콜백 형태(쿼리파라미터 3개)에 맞춰져 있음. 이니시스는 보통 POST 콜백 +
`authToken`/`authUrl`로 2단계 승인하는 구조라 형태가 다름 — 실제 이니시스 자료를 받으면
이 컨트롤러도 함께 재작업 필요 (지금은 추측으로 미리 만들지 않음).

## Toss Payments 연동 구조 (현재)

```
TossPaymentServiceImpl (PaymentGatewayService 구현)
└── confirmPayment(dto) → Toss 결제 승인 API 호출 성공 시 CashService.charge() 호출

TossApiClient (PaymentGatewayClient 구현)
└── cancelPayment(paymentKey, reason) → Toss 결제취소 API 호출 (CashService.refundCharge()에서 사용)
```

API 엔드포인트:
- 결제 승인: `POST https://api.tosspayments.com/v1/payments/confirm`
- 결제 취소: `POST https://api.tosspayments.com/v1/payments/{paymentKey}/cancel`

## 관련 엔티티/레포지토리

- `PaymentRequest` — 결제 요청 정보 (orderId, amount, userUid, status)
- `PaymentResultRepository` — 결제 결과 저장
- `TossPaymentShopRepository` — 샵별 결제 정보 (미사용 추정, 확인 필요)

## 이니시스 전환 시 확인/필요 사항

- [ ] MID(상점아이디), signKey/hashKey (테스트키 포함)
- [ ] 이니시스 연동 매뉴얼/API 문서 (웹표준결제 vs API 2.0 등 모듈 확인)
- [ ] 콜백 방식이 다르므로 `PaymentController` 재작업
- [ ] 팀 월회비 정기결제(`TeamFeeBillingService`, 현재 Toss 빌링키 기반)도 같이 이니시스로 옮길지 확인
- [ ] 카카오페이 간편결제 옵션 추가 (`client/src/views/cashCharge.vue` 결제수단 선택 — PG 조건상 카카오페이만 허용)

## 미완성 기능 (TODO)

- [ ] `PointHistoryService` 연계 — 결제 완료 후 포인트 적립 처리 (미착수)
- [ ] `GuestApplication.paymentCompleted` 플래그 업데이트 (guest 도메인과 연계, 미착수)

## 주의사항

- `WebClient` 사용 (Spring WebFlux) — blocking `.block()` 호출 중
- Toss API 인증: `Basic {Base64(secretKey:)}` 헤더
