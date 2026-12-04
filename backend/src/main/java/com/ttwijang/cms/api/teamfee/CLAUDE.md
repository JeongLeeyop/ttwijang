# TeamFee 도메인 (팀 가입비 + 월 회비)

## 회비 두 종류 — 결제 모듈이 다름 (2026-08)

| 구분 | 필드 | 성격 | 결제 수단 | 담당 서비스 |
|------|------|------|-----------|-------------|
| 가입비 | `Team.joinFee` | 1회성 | **보유 캐시(포인트) 차감** — 매치·게스트 참가비와 동일 | `TeamJoinFeeService` |
| 월 회비 | `Team.monthlyFee` | 매월 자동 | 이니시스 **이니라이트페이 빌링**(정기결제) | `TeamFeeBillingService` |

⚠️ 가입비는 2026-09에 **이니시스 일반결제창 → 캐시 차감**으로 바뀌었다. 되돌리지 말 것:
- 매치·리그·게스트 참가비가 전부 캐시 차감인데 가입비만 카드 결제라 예외적이었음
- 일반결제는 별도 계약·MID가 필요해(이니시스: "일반결제와 포인트충전 계약 동시 진행 불가")
  기능 자체가 막혀 있었는데, 캐시 차감은 이미 계약된 포인트충전 범위 안이라 그 의존이 사라짐
- 결제창·콜백·`PaymentRequest` 없이 `TeamJoinFeeService` 안에서 끝남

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
- BR-01-1a (2026-12-03): `completeIfAllFeesSettled`는 회원을 `entityManager.refresh(.., PESSIMISTIC_WRITE)`로 다시 읽고 판정한다 —
  호출부가 같은 요청에서 먼저 읽어 둔 옛 객체(open-in-view)로 판정하면 동시 호출 두 번이 둘 다 가입 확정해 memberCount가 2 올랐다.
- BR-01-2: 가입비 금액은 반드시 서버가 `Team.joinFee`에서 조회해 확정함 — 클라이언트가 보낸 금액을
  쓰면 위변조 가능.
- BR-01-3: 가입비 납부 여부는 별도 테이블 없이 `CashTransaction`(type=`USE`,
  referenceType=`TEAM_JOIN_FEE`, referenceUid=teamUid)을 단일 원천으로 판단.
  이 값은 **정산 집계도 같이 쓴다**(`settlement/CLAUDE.md`) — referenceType을 바꾸면 가입비가 팀에
  지급되지 않으니 양쪽을 같이 봐야 함. 상수는 `TeamJoinFeeService.REFERENCE_TYPE`.
- BR-01-4: 가입비는 매치 참가비와 함께 **팀 운영자에게 정산**된다(2026-09). 리그 참여비는 정산
  대상이 아니라 뛰장에 남는다 — 상세는 `settlement/CLAUDE.md`의 귀속 표 참고.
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
      카드 인증 완료 → 구독 PENDING → 첫 달 청구 성공 → 구독 ACTIVE
  두 단계 중 필요한 것이 모두 끝난 순간 → APPROVED (memberCount +1)
정기결제 첫 결제 실패 → PAYMENT_PENDING 유지(구독은 PENDING으로 남아 재시도 가능)
  └─ 하루 넘게 PENDING이면 배치가 1회 재시도, 그래도 실패하면 구독 CANCELLED + 알림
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
   - handleBillingReturn(): 구독을 **PENDING으로 저장만** 하고 프론트 결과 페이지로 302 리다이렉트.
     **여기서 청구하지 않는다**(아래 "빌키발급과 빌링승인 분리" 참고)

4. 첫 달 청구 — POST /api/team-fee/billing/first-charge (인증 필요, 결과 페이지가 호출)
   chargeFirstMonth(): 청구 → 성공 시 PENDING→ACTIVE + 가입 확정 판정(PAYMENT_PENDING→APPROVED)

5. 정기 청구(매일 배치, chargeSubscription 공용 private 메서드) — 발급과 별개 API
   POST https://iniapi.inicis.com/v2/pg/billing (JSON)
   hashData = SHA512(INIAPIKey+mid+type+timestamp+data), INIAPIKey는 inicis.billing-api-key
```

### ⚠️ 빌키발급과 빌링승인은 반드시 분리 (매뉴얼 명시 요구사항)

> 빌키발급결과 페이지 내 빌링승인 API를 연동하실 경우, 결과페이지 새로고침 또는 재호출 시
> **중복결제 이슈 발생** … 반드시 빌링키발급과 빌링승인 API를 분리하여 연동

2026-09 이전 구현은 `handleBillingReturn()` 안에서 첫 달 청구까지 했고, 게다가 호출될 때마다
**새 구독 row를 만들어서** moid(`teamfee-{subscriptionUid}-{period}`)가 매번 달라져 중복 방지
(`findBySubscriptionUidAndPeriod`)가 전혀 걸리지 않았다 — 실제로 중복 청구가 가능했다.

현재 구조(되돌리지 말 것):

- `handleBillingReturn()`은 기존 구독이 있으면 **재사용**해 빌키만 갱신하고 `PENDING`으로 둔다.
- 첫 청구는 `chargeFirstMonth()`로 분리. 이번 달 `PAID` 이력이 있으면 재청구하지 않는다.
- 사용자가 결과 페이지에 도달하지 못한 경우(중간 이탈)는 `sweepPendingFirstCharges()`가
  하루 뒤 배치에서 한 번 시도하고, 실패하면 `CANCELLED` + 알림.
- 회귀 방지 테스트: `TeamFeeBillingServiceFirstChargeTest` (가드를 빼면 실제로 실패함을 확인함)

### 동시 요청 이중 청구 방지 (2026-10-12 실서버 사고 후 보강)

실서버(테스트 MID)에서 **같은 구독에 1초 간격으로 2번 청구**된 건이 2건, 해지 후 재등록으로
**같은 달 3번 청구**된 건이 나왔다. "이번 달 PAID 있나?" 확인만 있고 잠금이 없어 동시 요청이 둘 다
통과했고, 확인 단위가 구독이라 재등록(새 구독 row)이면 같은 달을 또 청구했다. 현재 규칙:

- 모든 청구는 `inChargeTransaction`(REQUIRES_NEW + **READ_COMMITTED**) 안에서
  `lockMember`(team_member row `FOR UPDATE`)를 먼저 잡고 `chargeOncePerPeriod`를 거친다.
  RC인 이유: MySQL 기본 REPEATABLE READ면 잠금을 기다린 뒤에도 옛 스냅샷을 읽어 방금 커밋된 PAID를 못 본다.
- 납부 여부는 **팀+회원+월** 단위(`existsByTeamUidAndUserUidAndPeriodAndStatus`). 같은 달 재등록 시 청구 생략.
- 청구 트랜잭션과 후속 처리(활성화·가입 확정·알림) 트랜잭션을 분리 — 후속 처리 예외로 PAID 기록이 롤백되면 재시도 시 재청구됨.
- 이니시스 승인 이후 사용내역(CashTransaction) 기록 실패는 로그만 남김 — 예전엔 이걸 FAILED로 처리해 재청구 위험이 있었다.
  ⚠️ 기록은 **별도 트랜잭션(REQUIRES_NEW)** 으로 한다(2026-12-01, `recordCashHistory`). `recordTeamFeePayment`는 `@Transactional`이라
  같은 트랜잭션에 합류하면 예외를 catch해도 청구 트랜잭션이 rollback-only가 되어 커밋 시 PAID 기록이 롤백됐다(재청구 위험).
- 청구일(`billingDay`)이 그 달에 없으면(29~31일 등록) **말일에 청구**(`runDailyBilling`, 2026-12-01). 예전엔 그 달 청구가 통째로 빠졌다.
- 일일 배치는 구독별 개별 트랜잭션 — 한 건 예외로 앞선 승인 건들의 PAID 기록이 롤백되지 않게.
- 가입비(`TeamJoinFeeService.payJoinFee`)도 같은 방식(회원 row 잠금 + RC)으로 연타 이중 차감 방지.
- `team_fee_payment`에 (subscription_uid, period) 중복 row가 실데이터로 존재 → 단건 조회는
  `findFirstBySubscriptionUidAndPeriodOrderByCreatedDateDesc` 사용(유니크 인덱스는 데이터 정리 후 검토).
- 정기청구 호출 타임아웃 60초(`InicisBillingClient`, 2026-12-01) — 예전엔 없어서 응답이 안 오면 회원 잠금을 쥔 채 멈추고 03시 배치가 뒤 구독을 못 돌았다.
- 남은 위험(TODO): 이니시스 응답 타임아웃 시 실제로는 승인됐는데 FAILED로 기록될 수 있음 → 재시도 시 재청구 가능.
  이니시스 거래조회 API로 moid 승인 여부를 확인한 뒤 재청구하는 보강이 필요.

### customData(제공기간)

공식 데모는 `customData={"period":"yyyyMMdd"}`를 항상 같이 보낸다. 안 보내면 이니시스 응답의
`detailInfo.period`가 `null`로 남는다(실측 확인). 환금성 상품 심사 대상이라 비워두지 않는다.

⚠️ 데모(JSP)의 `.replace("\"", "&quot;")`는 값을 HTML 속성 안에 넣기 때문에 하는 이스케이프고,
브라우저가 파싱하며 되돌려서 **실제 전송값은 평문 JSON**이다. 우리 프론트는 `input.value`에 직접
대입(HTML 파싱 없음)하므로 `&quot;` 없이 평문 JSON을 넣어야 한다.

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

**→ 결론이 맞았음(2026-09-16).** 이니시스가 "정기결제(MOI8046973) 아이디 사용처리 하였으니 다시
확인바랍니다"라고 회신했고, 같은 요청을 다시 쏘니 `HTTP 200` + `resultCode=SUCCESS` +
`orderType=BILLKEY_ISSUANCE` + `companyName=리볼브`가 돌아옴. **코드 수정은 전혀 필요 없었다.**
결제 연동에서 500/이상 응답이 나오면 코드를 뜯기 전에 이 표부터 돌려볼 것.

## 테스트 모드 (`inicis.billing-test-mode`)

이니시스 안내(2026-09): **"테스트결제창으로도 심사는 가능, 실결제는 심사완료 후 사용가능."**
카드심사가 끝나기 전에는 실계약 MID로 실제 결제를 태울 수 없으므로 심사 기간에는 `true`로 둔다.

- `true` → 테스트 MID `INIBillTst` + 테스트 키 세트(`billing-test-*`)로 동작. 테스트 거래는
  실승인되지만 **당일 자정에 자동 취소**되므로 실제 청구로 남지 않는다.
- 심사/카드사 승인이 끝나면 **`false`로 바꾸기만 하면** 실계약 MID/키로 전환된다.
- 부팅 시 어느 모드인지 WARN/INFO 로그로 남음(`InicisBillingClient.logMode`) — 실서버에서
  테스트 모드로 떠 있는 걸 놓치지 않기 위함.

테스트 키 출처: `demo/테스트 정보.txt`의 "테스트 MID : INIBillTst (용도: 빌링(정기과금))" 항목.

## ⚠️ 미검증 (실거래 테스트로 확인 필요)

- [x] **빌키(billkey) 복호화 = 필요함. 방식 확정(2026-09-16 실측).**

  ```
  AES/CBC/PKCS5Padding,  key = INILite Key 원문 32바이트(AES-256),  IV = 16바이트 0
  ```

  복호화 전에는 청구가 `[1195][실시간빌링실패|빌링 미등록 거래]`로 실패했음(암호문을 빌키로
  보냈으니 당연). 문서에도 공식 데모(`INIbill_mo_return_new.jsp`는 복호화 없이 그대로 출력)에도
  방식이 없어서, 실제 발급받은 암호문에 후보를 대입해 찾아냄. 확정 근거:
  1. 결과가 **정확히 40자 hex** — 문서의 `billkey(40)`과 일치
  2. INILite 키를 쓴 후보들이 **뒤 24자를 공유** — CBC에서 IV는 첫 블록에만 영향을 주므로
     키가 맞다는 뜻이고, 0 IV일 때만 첫 블록까지 깨끗한 hex가 됨
  3. 키 길이 32바이트가 문서의 "AES256"과 맞아떨어짐

  회귀 방지 테스트: `InicisBillingClientBillKeyTest` (실제 암호문/기대값 그대로 고정).
  복호화 결과가 40자 hex가 아니면 **저장하지 않고 예외를 던짐** — 쓰레기 값을 저장하면 이후
  청구가 전부 [1195]로 죽어서 원인 찾기가 어려워지기 때문.

  ⚠️ **빌키를 무조건 URL 디코드하면 안 됨.** returnUrl은 폼 POST라 서블릿 컨테이너가 이미 본문을
  디코드해서 넘겨준다. 여기서 또 디코드하면 **base64의 `+`가 공백으로 바뀌어** 깨진다
  (`Illegal base64 character 20`). 2026-09-16에 실제로 터졌고, **`+`가 없는 빌키에서는 재현되지 않아**
  그 전 테스트는 멀쩡히 통과했었다. 그래서 `%`가 있을 때만 디코드하고(base64엔 `%`가 올 수 없음),
  이미 공백으로 깨진 값은 `+`로 되돌린다.
- [x] **빌키발급 hashData 인코딩 = HEX 확정(2026-09 실측)** — 테스트 MID(`INIBillTst`)와 실계약 MID
  양쪽으로 `inilitepay.inicis.com/pay/card/billing`에 직접 POST해서 확인함. hex는 정상 카드등록
  페이지(HTTP 200, `resultCode=SUCCESS`)가 뜨고, base64는 returnUrl로 즉시 되돌려보냄. 현재 구현(hex)이 맞음.
  (매뉴얼이 빌링승인 hashData를 `string(128)`이라고 적은 것도 SHA512 hex 128자를 뜻하므로 일관됨)
- [x] **정기청구 API의 `data` JSON 직렬화 = 현재 방식이 맞음(2026-09-16 실측).** 실제 청구 요청이
  해시 검증을 통과하고 카드망까지 도달해 업무 오류(`[1195]`)를 받아옴 — `[hashData]` 오류가 아니라는
  게 직렬화·해시가 맞다는 증거. 파라미터 표 순서(url, moid, goodName, buyerName, buyerEmail,
  buyerTel, price, billKey, authentification) + compact JSON이 정답.
  해시를 계산한 문자열이 그대로 전송되도록 본문 JSON을 직접 조립해 byte[]로 보낸다(Map으로 넘기면
  WebClient의 Jackson이 `data`를 다시 직렬화해 해시와 어긋날 수 있음 — 이 구조를 되돌리지 말 것).

### 청구 실패 시 원인 가리는 법

`InicisBillingClient`가 실패 시 응답 전문을 ERROR 로그로 남긴다. `resultMsg`로 갈린다:

| 응답 | 의미 |
|------|------|
| `[hashData] ...` | `data` 직렬화가 해시 계산과 어긋남 |
| `[1195][실시간빌링실패\|빌링 미등록 거래]` | 빌키가 잘못됨 — 복호화 실패, 또는 **다른 MID로 발급한 빌키**(테스트↔실계약 모드를 바꾸면 기존 빌키는 못 씀) |
| 그 외 카드사 오류 | 카드 한도/정지 등 실제 업무 오류 |

⚠️ `billing-test-mode`를 바꾸면 **MID가 바뀌므로 기존에 저장된 빌키는 전부 무효**가 된다
(빌키는 발급한 MID에 종속). 심사 완료 후 실계약 모드로 전환하면 테스트 중 등록한 구독은
정리하고 사용자가 카드를 다시 등록해야 함.
- [ ] 빌키 취소/삭제 API는 문서에 없음 — 해지 시 로컬 DB만 `CANCELLED` 처리, 이니시스 측 별도 해지 요청 없음.

## 주요 서비스 메서드

### `TeamFeeBillingService` (월 회비, 정기결제)

| 메서드 | 설명 |
|--------|------|
| `prepareBillingAuth` | 빌키 발급 요청 폼 필드 생성. PAYMENT_PENDING(최초) 또는 APPROVED+구독없음(재구독)만 허용 |
| `handleBillingReturn` | returnUrl 처리 — 구독을 PENDING으로 저장만(청구 안 함). 재호출 시 기존 구독 재사용 |
| `chargeFirstMonth` | 첫 달 청구(빌링승인) — 결과 페이지가 호출. 이번 달 PAID 이력 있으면 재청구 안 함 |
| `sweepPendingFirstCharges` | 하루 넘게 PENDING인 구독 정리 — 1회 재시도 후 실패 시 CANCELLED+알림 |
| `getMyStatus` | 마이페이지 화면용 — 남은 결제 단계(가입비/월회비) + 구독 상태 + 최근 결제내역 |
| `cancelSubscription` | 본인 ACTIVE 구독 해지 (접근 제한 없음) |
| `runDailyBilling` | 매일 03:00 배치 — billingDay 도래한 ACTIVE 구독 전부 청구 |

### `TeamJoinFeeService` (가입비, 1회성 일반결제)

| 메서드 | 설명 |
|--------|------|
| `payJoinFee` | 보유 캐시에서 차감 + 가입 완료 판정. 금액은 서버가 `Team.joinFee`로 확정. 잔액 부족 시 `CashService`가 막음 |
| `isJoinFeePaid` | CashTransaction(USE/TEAM_JOIN_FEE) 기준 납부 여부 확인 |

### `TeamFeeReportService` (운영자 회비·수입 조회, 2026-10)

팀 설정 > **회비·회원 관리** 화면(`client/src/views/teamMemberFee.vue`)용. 운영자(`team.ownerUid`)만 조회 가능.

| 메서드 | 설명 |
|--------|------|
| `getMemberFeeStatus` | `GET /api/team-fee/{teamUid}/members` — 팀원별 가입비 납부(`isJoinFeePaid`)·정기결제 상태(최근 구독)·이번 달 납부·마지막 납부. 팀에 해당 회비가 없으면 그 필드는 null. 결제 대기(PAYMENT_PENDING) 회원 포함 |
| `getMonthlyReport` | `GET /api/team-fee/{teamUid}/monthly?period=YYYY-MM` — **정산 기준**(`SettlementService.getModalItems` 재사용)이라 관리자 정산 화면과 숫자가 같다. 매치 참가비는 경기 완료 + 유예일 경과분만, 테스트 MID 회비는 제외 |

⚠️ 회원 현황의 "마지막 납부"는 `team_fee_payment` 원본이라 테스트 MID(`INIBillTst`) 건도 보인다 — 월별 수입(정산 기준)에는 안 잡히므로 테스트 데이터에선 두 화면 숫자가 다를 수 있다.

강제 탈퇴는 `TeamService.kickMember`(team 도메인) — 탈퇴 승인과 같은 공통 처리로 구독도 해지된다(BR-04와 동일, PENDING 구독 포함).

### `TeamMembershipCompletionService` (공통 가입 확정 판정)

가입비/월회비 완료 시점이 서로 달라서, 양쪽이 공통으로 호출하는 판정 로직을 분리해 둠.
가입비 납부 확인을 `TeamJoinFeeService`가 아니라 `PaymentRequestRepository`로 직접 하는 이유는
`TeamJoinFeeService`가 이 서비스를 주입받기 때문(순환 참조 방지).

## 정기 청구 시 팀·회원 상태 확인 (2026-12-04)

`billMonthly`는 청구 전에 팀이 `DELETED`이거나 회원이 없음/APPROVED·LEAVE_PENDING·PAYMENT_PENDING이 아니면 **청구하지 않고 구독을 CANCELLED**로 바꾼다.
예전엔 팀 삭제 승인이 구독을 해지하지 않았고 배치도 상태를 보지 않아 삭제된 팀 회비가 매달 청구됐다(`TeamService.approveDeleteTeam`도 이제 구독 해지).
