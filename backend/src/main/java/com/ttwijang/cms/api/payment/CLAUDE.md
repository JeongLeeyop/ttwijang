# Payment 도메인

## KG이니시스 INIpay PRO 연동 (2026-08, Toss에서 전환 완료)

`manual.inicis.com/pay/pro.html` 공식 문서 + 공식 JSP 샘플(`demo/JSP/1. 결제인증, 승인`) 기준으로 구현.
해시 공식은 문서에 실린 예시값으로 직접 재계산해 일치를 확인했음(추측 아님).

| 인터페이스 | 역할 | 구현체 |
|-----------|------|-------------|
| `PaymentGatewayService.confirmPayment(Map<String,String> callbackParams)` | 결제 콜백 처리 → 승인 API 호출 → 캐시 충전 | `InicisPaymentServiceImpl` |
| `PaymentGatewayClient.cancelPayment(tid, reason)` | 결제 취소(환불) — `CashService.refundCharge()`가 이 인터페이스로 의존 | `InicisApiClient` |

PG사에 다시 종속되지 않도록 인터페이스로 분리된 구조는 유지 — 콜백 필드명이 PG마다 완전히 다르므로
`confirmPayment`는 `Map<String,String>`을 그대로 받아 구현체가 알아서 해석함.

**주의(2026-08 실제 겪은 문제)**: 가맹점관리자 KEY 정보 화면에는 이름이 비슷한 키가 여러 개 있고
**서로 값이 다름** — 처음에 "signKey"라는 이름으로 받은 값을 `P_CHKFAKE` 계산에 썼더니 결제창에서
"해시 키가 설정되어 있지 않습니다" 에러가 남. 실제로 필요한 건 **"모바일 금액위변조 Hash Key"**였음
(`inicis.hash-key`). `inicis.api-key`/`api-iv`(INIAPI Key/IV, 취소·환불용)와도 다른 키이므로,
새 키를 받을 때는 반드시 정확한 항목명을 확인할 것.

## 결제 흐름

```
1. POST /api/client/payment/prepare
   - P_OID 생성, PaymentRequest 저장
   - P_CHKFAKE = BASE64(SHA512(P_AMT + P_OID + P_TIMESTAMP + HashKey)) 서버에서 계산해서 내려줌
     (signKey/HashKey는 절대 클라이언트에 노출하지 않음)

2. 프론트: INIPayPro_v2.js 로드 → INIPayPro.requestPayment(obj) 로 결제창(팝업) 오픈

3. 결제 완료 → 이니시스가 팝업을 통해 P_NEXT_URL(POST /api/client/payment/inicis/callback)로 콜백
   - InicisPaymentServiceImpl.confirmPayment()
     → P_STATUS 확인 → PaymentRequest 금액 검증
     → 승인요청: POST https://{P_IDCNAME}paypro.inicis.com/payment/v1/rest/payAppl.ini
       (P_MID, P_AUTH_TID, P_AMT, P_CHARSET / 응답은 JSON이 아니라 "key=value&..." NVP 형식)
     → 승인 성공 시 CashService.charge() 호출, paymentReferenceId = P_APPL_TID(승인거래번호)

4. PaymentController가 팝업을 닫고 opener(원래 탭)를 payment/result로 이동시키는 작은 HTML 응답
   (INIPayPro 결제창은 팝업 방식이라 Toss처럼 단순 리다이렉트가 안 됨 — window.opener 사용)
```

## 결제 취소(환불) — `InicisApiClient`

```
POST https://iniapi.inicis.com/api/v1/refund
hashData = HEX(SHA512(INIAPIKey + type + paymethod + timestamp + clientIp + mid + tid))
```

- **INIAPIKey는 signKey(HashKey)와 별도 값** — 가맹점관리자 ▶ 상점정보 ▶ 계약정보 ▶ KEY 정보 화면에서
  "INIAPI Key"라는 별도 항목으로 확인, `inicis.api-key`에 반영 완료(2026-08).
- `inicis.api-iv`(INIAPI IV)도 같은 화면에 같이 있는 값이지만 카드 환불에는 쓰이지 않음 — AES 암호화가
  필요한 건 가상계좌 환불의 `refundAcctNum`(환불계좌번호)뿐이고, 카드 환불은 파라미터를 그대로
  SHA512 해시하면 됨(`InicisApiClient`가 지금 하는 방식). 가상계좌를 취급하게 되면 그때 사용.
- `paymethod`는 카드 결제만 쓰므로 `"Card"`로 고정.
- `clientIp`는 현재 `127.0.0.1`로 하드코딩(TODO) — 이니시스 쪽에서 요청 서버 IP 화이트리스트를
  요구하는지 확인 후 실제 운영 서버 아웃바운드 IP로 교체 필요.

## 확인/미완성 사항

- [ ] **환불 실거래 테스트 필요** — INIAPI Key는 확보해 반영했으나(2026-08), 실제 승인 TID로 취소
  API를 호출해본 적은 없음. 테스트 계정(`INIpayTest`)으로 결제 → 환불까지 한 번 실행해서 검증 필요.
- [x] `clientIp` 하드코딩 — `inicis.client-ip` 설정값으로 분리, product 프로필에 실서버 IP(2026-08) 반영 완료.
  IP 화이트리스트 등록이 실제로 필요한지는 여전히 미확인(환불 실거래 테스트 시 같이 확인).
- [ ] **카카오페이 — 실결제 테스트로 "일반 결제창만 뜨고 카카오페이로 안 감" 확인됨(2026-08).**
  문서 확인 결과 `P_PAY_TYPE`은 `CARD:BANK:VBANK` 세 값뿐이고, 카카오페이 등 간편결제는
  `P_RESERVED.d_easypay`(간편결제 다이렉트 호출, 값은 "간편결제 코드")로 지정하는 게 맞음 — 이 부분은
  문서에 파라미터명까지는 명확히 나와 있어 추측 아님. 다만 실제 코드값 매핑 표는 문서 페이지 안에서
  클릭해야 열리는 팝업(`pay/pro.html`의 `#popup_90`, 정적 fetch로는 못 가져옴)에 있어서 아직 못 구했음.
  `manual.inicis.com/pay/pro.html`에서 "간편결제" 링크를 직접 클릭해 코드값을 확보하거나 이니시스에
  문의 필요. 확보되면 `cashCharge.vue`의 `handleCharge()`에서 `paymentMethod === 'KAKAOPAY'`일 때
  `P_RESERVED: JSON.stringify({ d_easypay: '<코드>' })`를 obj에 추가.
- [ ] 팀 월회비 정기결제(`TeamFeeBillingService`, 현재 Toss 빌링키 기반)를 이니시스 빌링(`bill.html`,
  `demo/Nodejs`/`demo/JSP`에 정기과금 샘플 없음 — 별도 다운로드 필요)으로 옮기는 작업은 아직 미착수.
- [ ] `PointHistoryService` 연계 — 결제 완료 후 포인트 적립 처리 (미착수)
- [ ] `GuestApplication.paymentCompleted` 플래그 업데이트 (guest 도메인과 연계, 미착수)

## 관련 엔티티/레포지토리

- `PaymentRequest` — 결제 요청 정보 (orderId, amount, userUid, status)
- `PaymentResultRepository` — 결제 결과 저장 (레거시, 미사용 추정)
- `TossPaymentShopRepository` — 샵별 결제 정보 (레거시, 미사용 추정)

## 참고 자료

- 이니시스 공식 매뉴얼: `manual.inicis.com/pay/pro.html`(일반결제), `cancel.html`(취소/환불), `bill.html`(빌링)
- 공식 샘플 다운로드본이 리포지토리 루트 `demo/`에 있음 (JSP=자바 기준 참고, Node.js는 미사용)
- 테스트 계정: MID `INIpayTest`, 모바일 hashkey(`inicis.hash-key`에 해당) `3CB8183A4BE283555ACC8363C0360223`,
  INIAPI Key `ItEQKi3rY7uvDS8l` — `demo/테스트 정보.txt`에는 이거 말고 "signkey"라는 값도 따로 있는데
  그건 P_CHKFAKE 계산에 쓰는 값이 아니었음(위 "주의" 참고). 상세는 해당 파일 참고 (실제 운영 값과는 다름)

## 주의사항

- `WebClient` 사용 (Spring WebFlux) — blocking `.block()` 호출 중
- 승인 API(`payAppl.ini`) 응답은 JSON이 아니라 NVP(`key=value&key=value`) — `parseNvp()`로 직접 파싱
