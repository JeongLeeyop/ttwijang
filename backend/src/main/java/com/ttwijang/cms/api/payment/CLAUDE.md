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

**참고**: 팀 월회비 정기결제(빌링)는 이 PRO 모듈과 **완전히 다른 별개 모듈**("이니라이트페이")을 씀 —
JS SDK도 없고 팝업도 아닌 풀페이지 form 리다이렉트 방식이며, 해시 키도 이 문서의 signKey/hash-key/
api-key 중 어느 것도 아닌 "INILite Key"라는 4번째 값을 씀. 자세한 내용은 `api/teamfee/CLAUDE.md` 참고.

**주의(2026-08 실제 겪은 문제)**: 가맹점관리자 KEY 정보 화면에는 이름이 비슷한 키가 여러 개 있고
**서로 값이 다름** — 처음에 "signKey"라는 이름으로 받은 값을 `P_CHKFAKE` 계산에 썼더니 결제창에서
"해시 키가 설정되어 있지 않습니다" 에러가 남. 실제로 필요한 건 **"모바일 금액위변조 Hash Key"**였음
(`inicis.hash-key`). `inicis.api-key`/`api-iv`(INIAPI Key/IV, 취소·환불용)와도 다른 키이므로,
새 키를 받을 때는 반드시 정확한 항목명을 확인할 것.

## 결제창 표시 방식 — P_DEVICE_TYPE을 넘기지 않고 SDK 자동 판별에 맡김 (2026-09)

`INIPayPro_v2.js`의 `submit()` 분기를 실제로 뜯어보고 확인한 내용:

| boolMobile(SDK 자체 UA 판별) | P_DEVICE_TYPE | 결제창 표시 방식 |
|---|---|---|
| true | MOBILE | `target="_self"` **전체 페이지 이동** |
| * | WEB | 화면 위에 **iframe 모달**(`.inipaypro_modal`, `position:fixed; width:100%; height:100%`) |
| false | MOBILE | `target="_self"` 전체 페이지 이동 |

`requestPayment()`는 **`P_DEVICE_TYPE`을 안 넘기면 빈 값으로 필드를 만든 뒤 `boolMobile`로 채운다.**
공식 데모(`proDemo.php`)도 빈 값으로 보내 이 경로를 탄다. 그래서 우리도 넘기지 않는다.

⚠️ **`'MOBILE'` 고정으로 두지 말 것 (2026-09 실제로 겪은 장애).** PC에서도 모바일 결제창이 떠서
카드사가 앱카드(등록된 스마트폰) 인증을 요구 → **"카드사에 등록된 OS 및 스마트폰 이외에는 모바일
결제를 이용하실 수 없습니다.(2141)"** 로 PC 결제가 전부 막혔음. 한동안 480px 고정폭 레이아웃에서
iframe 모달이 안 맞는다는 이유로 MOBILE 고정을 썼는데, 그 대가가 PC 결제 불가였음.

우리가 UA를 직접 판별해 넣는 것도 안 됨 — SDK의 `boolMobile`과 어긋날 수 있다.
예: **안드로이드 태블릿**은 UA에 `Mobile`이 없어 SDK는 `WEB`으로 보지만 `/Mobi|Android|iPhone|iPad/`
같은 단순 정규식은 `MOBILE`로 본다. 그러면 `!boolMobile && MOBILE` 분기를 타서 같은 2141이 난다.
SDK에 맡기면 보내는 값과 분기 기준이 구조적으로 항상 일치한다.

주의할 점:
- 표시 방식이 기기마다 다르므로 **콜백 HTML이 세 경우를 모두 처리해야 함** — 전체 페이지(`location`),
  iframe(`window.parent`), 팝업(`window.opener`). `PaymentController.paymentResultHtml` 참고.
  iframe 분기를 빠뜨리면 PC에서 결과 페이지가 모달 안 작은 iframe에 렌더링된다.
- 모바일은 전체 페이지 이동이라 SPA가 이니시스 도메인으로 **완전히 벗어남**. 돌아올 때 화면 state가
  초기화되므로 결과 페이지가 필요한 데이터를 다시 조회해야 함.
- `window.open`을 가로채 팝업 위치를 잡던 예전 코드(`openCenteredPopup`)는 제거함. SDK에서
  `window.open`은 `directPay`(간편결제 다이렉트 호출) 경로에서만 쓰는데 우리는 안 씀.
- ⚠️ SDK는 `P_DEVICE_TYPE`이 `'WEB'`으로 정해지고 `P_RESERVED` 필드가 존재하면 `JSON.parse(P_RESERVED)`
  를 한다. **P_RESERVED는 항상 JSON 문자열로 보낼 것** — 옵션을 여러 개 쓰면 한 객체에 합쳐서 보냄.

## 앱(웹뷰) 환경 대응 (2026-08, manual.inicis.com/pay/pro.html "(WebView) 앱 연동 참고사항" 기준)

`app/`(Flutter `flutter_inappwebview` 셸) 안에서 결제할 때는 일반 모바일 브라우저와 다르게
추가로 처리해야 하는 게 있음 — 문서에서 확인한 내용을 아래처럼 반영함:

- **팝업(window.open) 지원**: `INIPayPro.requestPayment()`가 결제창을 팝업으로 여는데, 웹뷰
  기본 설정으로는 이 호출이 무시됨. `app/lib/screens/webview_screen.dart`에
  `javaScriptCanOpenWindowsAutomatically`/`supportMultipleWindows` 켜고 `onCreateWindow`에서
  `app/lib/screens/payment_popup_screen.dart`(신규, windowId 바인딩)를 새 라우트로 띄우도록 구현함.
- **카드/은행/간편결제 앱 전환**: `shouldOverrideUrlLoading`으로 비-http(s) 스킴을 OS에 넘기는
  로직을 `app/lib/utils/webview_url_scheme_handler.dart`로 공용화해서 메인/팝업 웹뷰 둘 다 사용.
  Android 11(API 30)+ 패키지 가시성 제한 때문에 `AndroidManifest.xml`의 `<queries>`에 카드/은행/
  간편결제 앱 패키지명을 전부 등록해야 함(안 하면 설치돼 있어도 마켓으로 이동해버림) — 문서에 실린
  전체 목록 반영 완료.
- **iOS 앱 전환/복귀**: `Info.plist`에 `LSApplicationQueriesSchemes`(카드/은행/간편결제 앱 스킴
  전체)와 자체 스킴(`ttwijang`, `CFBundleURLTypes`) 등록. 신용카드 결제 시
  `P_RESERVED = {"app_scheme":"ttwijang://"}`를 실어 보내야 앱카드/계좌이체 앱이 결제 후 우리 앱으로
  돌아옴(iOS 전용 요구사항, Android는 해당 없음) — `client/src/utils/nativeApp.ts`의
  `isNativeApp()+isIOS()`가 참일 때만 `cashCharge.vue`/`teamFeeManage.vue`에서 붙임(일반 모바일
  브라우저 사용자에게 실재하지 않는 스킴을 보내면 오히려 복귀가 깨질 수 있어서 조건부로만 전송).
- **User-Agent는 절대 변경 안 함** — 카드사 ACS 페이지가 UA를 검증해서 임의로 바꾸면 인증 실패
  발생. 네이티브 앱 감지는 UA 대신 `initialUserScripts`로 문서 시작 시점에
  `window.__TTWIJANG_APP__ = true`를 주입하는 방식을 씀.

⚠️ **P_RESERVED 형식**: 문서 iOS 섹션엔 `app_scheme=가맹점스키마명://`(raw key=value)로 나와 있지만,
PRO 결제창에 그대로 보냈더니 iOS 앱에서 **"P_RESERVED 데이터 세팅이 잘못되었습니다"**로 결제창이 막혔음
(2026-10 TestFlight). 지금은 `{"app_scheme":"ttwijang://"}` JSON으로 보냄 — 결제 후 앱 복귀까지
iOS 실기기에서 확인 필요.

## 결제 용도(PaymentRequest.purpose) — 결제창/콜백 공용

이 PRO 결제창은 **캐시 충전**과 **팀 가입비** 두 용도가 공유함. `PaymentRequest.purpose`로 구분되며
승인 완료 후 `InicisPaymentServiceImpl`이 여기서 분기함(`CASH_CHARGE`→`CashService.charge()`,
`TEAM_JOIN_FEE`→`TeamJoinFeeService.completeJoinFeePayment()`). 콜백이 팝업을 닫고 opener를 보낼
결과 페이지도 purpose에 따라 다름.

결제창 파라미터 생성은 `InicisCheckoutService.prepare()`로 공용화되어 있음 — **금액은 반드시 호출하는
서비스가 서버에서 확정한 값을 넘겨야 함**(가입비는 `Team.joinFee` 조회값 사용, 클라이언트 값 신뢰 금지).

## 결제 흐름

```
1. POST /api/client/payment/prepare (캐시충전) 또는 /api/team-fee/join-fee/prepare (가입비)
   - P_OID 생성, PaymentRequest 저장(purpose 포함)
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

## 콜백 검증 · 망취소 (2026-11-30)

콜백(P_NEXT_URL)은 사용자 브라우저가 보내는 POST라 **값을 전부 위조할 수 있다**(경로도 permitAll). 그래서 `InicisPaymentServiceImpl`은:

- `P_IDCNAME`을 문서 값 **`fc`/`ks`/`stg`만 허용**. 예전엔 그대로 호스트에 끼워 넣어 `evil.com/x?` 같은 값으로 승인 요청을
  공격자 서버로 보내고 가짜 `P_STATUS=00`으로 **무료 충전이 가능했다.**
- 승인 요청의 `P_MID`는 `inicis.mid`, `P_AMT`는 `PaymentRequest.amount`(콜백 값 안 씀).
- 승인 응답의 `P_OID`·`P_AMT`·`P_MID`를 대조(응답에 있을 때만 — 없으면 WARN), `P_APPL_TID`는 필수.
- 승인 후 검증 실패·충전 실패 시 **망취소** `https://{P_IDCNAME}paypro.inicis.com/payment/v1/rest/payNetCancel.ini`
  (P_MID, P_AUTH_TID, P_AMT, P_OID, P_CANCEL_MSG, P_TIMESTAMP, P_CHKFAKE=BASE64(SHA512(P_AMT+P_OID+P_TIMESTAMP+HashKey))).
  가능 시간: 승인TID 기준 1분 이내. 망취소도 실패하면 `망취소 실패 — 이니시스 관리자에서 수동 취소 필요` ERROR 로그.
- `PaymentRequest`는 `findByOrderIdForUpdate`로 잠가 같은 주문 콜백 동시 도착 시 한 번만 충전.
  ⚠️ 잠금 직후 `entityManager.refresh(.., PESSIMISTIC_WRITE)` 필수(2026-12-01) — 컨트롤러가 같은 트랜잭션에서 주문을 먼저 읽어 두기 때문에,
  refresh 없이는 Hibernate가 잠금 쿼리 결과를 무시하고 옛 객체(status=0)를 돌려줘 잠금이 무력했다.
- 승인 응답 `P_TYPE=VBANK`(가상계좌)는 충전하지 않고 망취소 — 결제수단(`P_PAY_TYPE=CARD`)은 브라우저 값이라 바꿀 수 있고,
  가상계좌 승인은 입금 전 "계좌 발급"이라 그대로 충전하면 돈 없이 캐시가 생긴다. 입금통보(P_NOTI_URL) 처리는 없음.
- 주문번호 = MID + 밀리초 + 난수 4자리(2026-12-01). 밀리초만 쓰면 동시 요청끼리 겹쳤다(`order_id` 유니크 제약 없음).
- 승인 요청 자체가 타임아웃·연결 끊김이면(응답 불명) 승인됐을 수 있으므로 **망취소 후 실패 처리**(2026-12-01).
- 이 클래스와 `InicisApiClient`(환불)는 `WebClient.builder().build()`라 타임아웃 설정이 없다 → `.block(30초)`. 없으면 응답이 안 올 때
  주문 행·지갑 잠금을 쥔 채 무기한 대기했다. 환불이 타임아웃이면 `환불 결과 불명` ERROR — 실제로 취소됐을 수 있어 수동 대사 필요.
- ⚠️ 커밋(컨트롤러 트랜잭션 종료) 자체가 실패하면 망취소가 안 된다 — 남은 위험.
- [ ] 망취소 실거래 미검증 — 테스트 MID로 승인 직후 강제 예외를 내 확인 필요.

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
- `clientIp`는 `inicis.client-ip` 설정값 사용(product 프로필엔 실서버 IP 반영 완료, 2026-08).

## 확인/미완성 사항

- [ ] **환불 실거래 테스트 필요** — INIAPI Key는 확보해 반영했으나(2026-08), 실제 승인 TID로 취소
  API를 호출해본 적은 없음. 테스트 계정(`INIpayTest`)으로 결제 → 환불까지 한 번 실행해서 검증 필요.
- [x] `clientIp` 하드코딩 — `inicis.client-ip` 설정값으로 분리, product 프로필에 실서버 IP(2026-08) 반영 완료.
  IP 화이트리스트 등록이 실제로 필요한지는 여전히 미확인(환불 실거래 테스트 시 같이 확인).
- [x] **카카오페이 — 별도 처리 불필요함을 실결제 테스트로 확인(2026-08).** `P_PAY_TYPE: 'CARD'`로
  요청한 결제창 안에 카카오페이 등 간편결제 버튼이 함께 노출됨 — 이니시스 PRO 모듈은 카드/간편결제를
  구분하지 않는 통합 결제창으로 제공되는 게 맞았음. 그래서 프론트(`cashCharge.vue`)의 결제수단 사전
  선택 UI(신용카드/카카오페이 버튼)를 제거하고 금액만 선택해 바로 결제창을 띄우도록 단순화함.
  (참고: `P_RESERVED.d_easypay`로 특정 간편결제사를 다이렉트 호출하는 옵션도 문서상 존재하긴 하나,
  통합 결제창이 이미 잘 동작하므로 현재는 불필요 — 코드값도 미확보 상태.)
- [x] 팀 월회비 정기결제(`TeamFeeBillingService`)를 Toss 빌링키에서 이니시스 이니라이트페이 빌링으로
  이관 완료(2026-08, `demo/정기결제/` 공식 샘플로 검증). 빌키 복호화 등 남은 블로커는
  `api/teamfee/CLAUDE.md` 참고.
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
