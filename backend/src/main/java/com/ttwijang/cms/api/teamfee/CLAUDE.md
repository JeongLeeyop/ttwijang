# TeamFee 도메인 (팀 가입비 + 월 회비)

## 회비 두 종류 — 결제 모듈이 다름 (2026-08)

| 구분 | 필드 | 성격 | 결제 수단 | 담당 서비스 |
|------|------|------|-----------|-------------|
| 가입비 | `Team.joinFee` | 1회성 | 이니시스 **INIpay PRO 일반결제창**(카드+간편결제 통합, 팝업) — 캐시충전과 동일 모듈 | `TeamJoinFeeService` |
| 월 회비 | `Team.monthlyFee` | 매월 자동 | 이니시스 **이니라이트페이 빌링**(정기결제) | `TeamFeeBillingService` |

둘 다 **선택사항** — 가입비만, 월회비만, 둘 다, 둘 다 없음(무료) 네 조합 모두 가능. 필요한 결제 단계만 거침.

## 비즈니스 규칙

- BR-01: 회비 있는 팀도 가입 신청 시점에는 결제하지 않음(2026-08 개편).
  일반 가입 신청(PENDING) → 운영자 승인 시 `PAYMENT_PENDING`으로 전환 + 알림 발송 →
  신청자가 마이페이지 "정기결제 관리"에서 **필요한 결제를 모두** 완료해야 비로소 `APPROVED`(가입 완료).
  운영자가 거절하면 결제 자체가 없었으므로 환불 이슈가 발생하지 않음(개편 전엔 결제 먼저 하고 거절당하는
  문제가 있었음).
- BR-01-1: 가입비와 월회비가 둘 다 있으면 **둘 다 끝나야** APPROVED로 전환됨. 어느 쪽이 먼저 끝날지
  알 수 없으므로 양쪽 완료 시점에서 공통으로 `TeamMembershipCompletionService.completeIfAllFeesSettled()`를
  호출해 판정함(한쪽만 끝난 상태면 아무 일도 일어나지 않고 PAYMENT_PENDING 유지).
- BR-01-2: 가입비 금액은 반드시 서버가 `Team.joinFee`에서 조회해 확정함 — 클라이언트가 보낸 금액을
  쓰면 위변조 가능(P_CHKFAKE도 이 금액 기준이고 승인 시 재검증됨).
- BR-01-3: 가입비 납부 여부는 별도 테이블 없이 `PaymentRequest`(purpose=`TEAM_JOIN_FEE`, status=1)를
  단일 원천으로 판단.
- BR-02: 정기결제 등록(`prepareBillingAuth`)은 `PAYMENT_PENDING`(최초 가입) 또는 이미 `APPROVED`인데
  구독이 없거나 취소된 상태(재구독)에서만 가능. 이미 `ACTIVE` 구독이 있으면 재등록 불가.
- BR-03: 정기결제 해지(`cancelSubscription`)는 접근 제한(팀 이용 차단)을 걸지 않음 — 2026-08 기준
  범위 제외로 확정됨(사용자 요청). 해지해도 팀에서 제외되지 않고, 다음 청구부터 자동결제만 중단됨.
- BR-04: 팀 탈퇴 승인(`TeamService.processLeaveRequest` approved=true) 시 해당 사용자의 `ACTIVE` 구독을
  자동으로 `CANCELLED` 처리함 — 탈퇴 후에도 매일 배치가 계속 청구하던 버그 수정(2026-08).
- BR-05: 정기결제(첫 달/매월)는 `CashService.recordTeamFeePayment()`로 `CashTransaction`(`TEAM_FEE` 타입)에도
  기록됨 — 단, 지갑 잔액과는 무관한 **기록성 엔트리**(카드로 직접 청구되는 결제라 잔액 변동 없음).

## 관련 엔티티

- `TeamMember.status` — `PAYMENT_PENDING`(정기결제 등록 대기), `APPROVED`(가입 완료) 등. `team/CLAUDE.md` 참고.
- `TeamFeeSubscription` — 구독 단위(`ACTIVE`/`CANCELLED`). **teamUid+userUid당 여러 건 존재 가능**(해지 후
  재구독 시 새 row 생성) — 조회는 반드시 `findTopByTeamUidAndUserUidOrderByCreatedDateDesc`로 가장 최근 것만.
- `TeamFeePayment` — 매월 청구 내역 1건씩(`PAID`/`FAILED`). `tossPaymentKey` 컬럼명은 레거시지만 실제로는
  이니시스 `tid`(거래번호)를 저장함(컬럼 리네임 마이그레이션 도구가 없어 이름은 유지, `payment/CLAUDE.md`의
  `paymentUid`/`P_APPL_TID` 관행과 동일).

## 상태 흐름 (TeamMember, 회비 있는 팀 기준)

```
가입 신청 → PENDING
운영자 승인 → PAYMENT_PENDING (memberCount 아직 증가 안 함)
  ├─ 가입비 결제(있는 경우) — 이니시스 일반결제 팝업
  └─ 정기결제 등록(있는 경우) — 이니라이트페이 빌링
  두 단계 중 필요한 것이 모두 끝난 순간 → APPROVED (memberCount +1)
정기결제 첫 결제 실패 → PAYMENT_PENDING 유지(구독은 CANCELLED로 롤백, 재시도 가능)
탈퇴 승인 → TeamMember 삭제 + 구독 CANCELLED
```

무료 팀(`joinFee`/`monthlyFee` 둘 다 없음/0)은 기존과 동일하게 승인 즉시 `APPROVED`.

## KG이니시스 이니라이트페이(빌링) 연동 스펙

`manual.inicis.com/pay/bill.html` + 공식 데모(`demo/정기결제/INIbill_mo_req_new.jsp`,
`INIbill_mo_return_new.jsp`)로 검증. **PRO 모듈(캐시충전, `payment/CLAUDE.md` 참고)과 완전히 다른 별개
모듈** — 팝업이 아니라 풀페이지 form POST 리다이렉트 방식이고 JS SDK도 필요 없음.

```
1. POST /api/team-fee/billing/prepare
   - hidden form에 채울 필드 전체(mid, orderId, price, goodName, buyerName/Email/Tel,
     timestamp, hashData, returnUrl, clientIp, url, merchantRedirectData) 반환
   - hashData = SHA512(price+mid+orderId+timestamp+INILitekey) — INILite key는 signKey/
     모바일 hashkey/INIAPI key와 다른 4번째 키(가맹점관리자 KEY 정보 화면 "INILite/Express Key")
   - merchantRedirectData에 teamUid|userUid를 실어보냄 — returnUrl에서 이 값으로 어떤 신청 건인지
     복원함(이니시스는 이 필드를 그대로 echo해줌, 공식 문서에 명시된 용도)

2. 프론트: hidden <form target="_self">를 https://inilitepay.inicis.com/pay/card/billing 으로 submit
   (풀페이지 이동, 팝업 아님 — INIPayPro와 다름)

3. 이니시스 카드 인증 완료 → returnUrl(POST /api/team-fee/billing/return)로 결과 전달
   - resultCode(SUCCESS/실패), billkey(AES256 암호화+URL인코딩, 복호화 필요), tid, cardNumber, cardCompanyName 등
   - handleBillingReturn(): billkey 복호화 → TeamFeeSubscription 저장(ACTIVE) → 첫 달 즉시 청구 →
     성공 시 PAYMENT_PENDING→APPROVED 전환(or 재구독이면 상태 유지) → 프론트 결과 페이지로 302 리다이렉트

4. 정기 청구(매일 배치, chargeSubscription 공용 private 메서드) — 발급과 별개 API
   POST https://iniapi.inicis.com/v2/pg/billing (JSON)
   hashData = SHA512(INIAPIKey+mid+type+timestamp+data), INIAPIKey는 inicis.api-key 재사용(환불과 공유)
```

## MID / 키 세트 (2026-09 실계약 값 반영 완료)

⚠️ **정기결제는 일반결제(PRO)와 MID부터 키까지 전부 별개로 발급됨.** 값이 서로 다르므로 절대 섞어
쓰지 말 것 — `InicisBillingClient`는 `inicis.billing-*` 계열만 참조함.

| 용도 | 설정 키 | 쓰이는 곳 |
|------|---------|-----------|
| 정기결제 전용 MID | `inicis.billing-mid` | 빌키 발급 폼, 정기청구 API |
| INILite Key | `inicis.inilite-key` | 빌키 발급 요청 hashData |
| INIAPI Key | `inicis.billing-api-key` | 정기청구(빌링승인) API hashData |
| INIAPI IV / signKey / 모바일 Hash Key | `inicis.billing-api-iv` 등 | **현재 미사용** — 빌키 복호화가 필요해지면 후보값 |

일반결제용(`inicis.mid`, `inicis.api-key`, `inicis.hash-key`)은 캐시충전·가입비 전용이라 별개.

## 빌키 발급 요청 진단 방법 (2026-09 실제로 쓴 방법)

카드 등록 시 이니시스 페이지에서 에러가 나면, 우리 코드 문제인지 이니시스 쪽 문제인지
**요청을 직접 쏴보면 바로 갈린다.** `inilitepay.inicis.com/pay/card/billing`에 폼 필드를
그대로 POST해서 응답을 보면 됨:

| 증상 | 의미 |
|------|------|
| `resultCode=FAIL` + `[hashData] 해시데이터 검증에 실패` | MID는 정상 인식됨. **해시 계산이나 INILite key가 틀림** |
| 정상 카드등록 페이지(HTTP 200) | 요청 정상. 정상 동작 |
| **HTTP 500** | 해시 검증은 통과했는데 그 이후에서 터짐 → 우리 요청 문제 아님. **가맹점(MID) 설정 미완료**(카드사 심사 전이라 결제수단이 하나도 안 붙은 상태 등) — 이니시스에 문의할 것 |

2026-09에 실제로 이 방법으로 500 원인을 가려냄: 테스트 MID는 200인데 실계약 MID만 500,
그런데 실계약 MID에 **일부러 틀린 해시**를 보내면 정상적으로 FAIL이 돌아옴 → 우리 요청·키는
모두 정상이고 이니시스 쪽 가맹점 설정이 미완료라고 결론.

## ⚠️ 미검증 (실거래 테스트로 확인 필요)

- [ ] **빌키(billkey) 복호화 필요 여부** — 문서에는 "AES256 암호화 + URL Encode된 값, 복호화 필요"라고
  적혀 있는데, 정작 공식 데모(`demo/정기결제/INIbill_mo_return_new.jsp`)는 복호화 없이 그대로 출력함.
  복호화 방식(키/IV/모드)도 문서에 없고 "복호화샘플" 파일도 못 받았으며, 받은 키들이 이중 Base64라
  길이만으로 AES128/192/256을 단정할 수 없어 **추측하지 않고** 일단 URL 디코드만 해서 저장함
  (`InicisBillingClient.normalizeBillKey`). 판별 방법:
  **빌키 발급 → 청구까지 한 번 돌려보면 됨.** 청구 성공하면 복호화 불필요(현재 코드 그대로 OK),
  빌키 오류가 나면 이니시스에 복호화샘플 요청 후 `normalizeBillKey`에만 로직 추가하면 됨.
- [x] **빌키발급 hashData 인코딩 = HEX 확정(2026-09 실측)** — 테스트 MID(`INIBillTst`)로
  `inilitepay.inicis.com/pay/card/billing`에 직접 POST해서 확인함. hex는 정상 카드등록 페이지(HTTP 200)가
  뜨고, base64는 returnUrl로 즉시 되돌려보냄. 현재 구현(hex)이 맞음.
- [ ] **정기청구 API의 `data` JSON 직렬화 방식 미검증** — 문서에 예시가 없어 파라미터 표 순서대로
  구현함. 빌키를 실제로 발급받은 뒤 청구까지 돌려봐야 확인됨.
- [ ] 빌키 취소/삭제 API는 문서에 없음 — 해지 시 로컬 DB만 `CANCELLED` 처리, 이니시스 측 별도 해지 요청 없음.

## 주요 서비스 메서드

### `TeamFeeBillingService` (월 회비, 정기결제)

| 메서드 | 설명 |
|--------|------|
| `prepareBillingAuth` | 빌키 발급 요청 폼 필드 생성. PAYMENT_PENDING(최초) 또는 APPROVED+구독없음(재구독)만 허용 |
| `handleBillingReturn` | returnUrl 처리 — 구독 저장, 첫 달 청구, 가입 완료 판정/재구독 처리 |
| `getMyStatus` | 마이페이지 화면용 — 남은 결제 단계(가입비/월회비) + 구독 상태 + 최근 결제내역 |
| `cancelSubscription` | 본인 ACTIVE 구독 해지 (접근 제한 없음) |
| `runDailyBilling` | 매일 03:00 배치 — billingDay 도래한 ACTIVE 구독 전부 청구 |

### `TeamJoinFeeService` (가입비, 1회성 일반결제)

| 메서드 | 설명 |
|--------|------|
| `prepareJoinFeePayment` | 이니시스 일반결제창(PRO) 파라미터 생성. 금액은 서버가 `Team.joinFee`로 확정 |
| `isJoinFeePaid` | PaymentRequest 기준 납부 여부 확인 |
| `completeJoinFeePayment` | 승인 완료 후처리 — 캐시 사용내역 기록 + 가입 완료 판정 (`InicisPaymentServiceImpl`이 호출) |

### `TeamMembershipCompletionService` (공통 가입 확정 판정)

가입비/월회비 완료 시점이 서로 달라서, 양쪽이 공통으로 호출하는 판정 로직을 분리해 둠.
가입비 납부 확인을 `TeamJoinFeeService`가 아니라 `PaymentRequestRepository`로 직접 하는 이유는
`TeamJoinFeeService`가 이 서비스를 주입받기 때문(순환 참조 방지).
