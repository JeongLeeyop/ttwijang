# User 도메인

## 서비스 구조

이 도메인은 서비스가 **두 개**로 분리되어 있습니다.

| 서비스 | 대상 | 주요 기능 |
|--------|------|-----------|
| `ClientUserService` | 일반 사용자 (앱) | 회원가입, 내 정보, 회원탈퇴, 비밀번호 재설정 |
| `UserService` | 관리자 (어드민) | 사용자 목록/수정/삭제, 매니저 관리 |

둘 다 **Interface + Impl 패턴** (같은 파일에 package-private Impl 구현).

## 역할 (UserRole.roleCode)

| 역할 | 대상 |
|------|------|
| `ROLE_USER` | 일반 사용자 (ClientUserService.join 시 자동 부여) |
| `ROLE_SHOP_ADMIN` | 매니저/샵 관리자 |

## 일반 사용자 (ClientUserService) 주요 규칙

- `userId` = `email` (이메일로 로그인)
- 가입 시 중복 체크: **이메일** + **휴대폰 번호(`concatNumber`)**
- 주소 입력 시 Kakao API로 위도(`Lat`)/경도(`Lon`) 자동 변환
- 탈퇴는 **익명화(soft delete)** — 아래 "회원 탈퇴" 참고

## 회원 탈퇴 (`withdraw`, 2026-09-30)

user 행은 **삭제하지 않고 개인정보만 지운다.** user를 참조하는 테이블이 20개 넘게 있어(캐시·매치·결제·정산 등)
실제 삭제하면 FK 오류/고아 데이터가 생기고, 결제 기록 5년 보관 의무와도 충돌하기 때문.
⚠️ 다시 `userRepository.delete`로 바꾸지 말 것.

1. 팀 운영자(삭제 완료 팀 제외)면 거부 — `TeamService.assertCanWithdraw`
2. 팀 소속 전부 삭제 + 인원수 감소 + 활성 정기결제 해지 — `TeamService.removeAllMembershipsOnWithdraw`
3. 잔여 캐시 소멸 — `CashService.forfeitOnWithdraw` (EXPIRE, referenceType=`WITHDRAW`, 환불 없음·화면에서 동의)
4. `UserRole`·`UserFcmToken`·게시글·OAuth 액세스/리프레시 토큰 삭제
5. `WithdrawHistory`에 uid·사유만 기록(이름·아이디는 저장 안 함)
6. 익명화: 이름 "탈퇴한 회원", `userId`/`email` → `withdrawn_{uid}` 자리표시 값(**email은 NOT NULL+UNIQUE라 null 불가**),
   `provider`/`providerId` → null(같은 소셜 계정으로 오면 새 회원 가입), 나머지 개인정보 null,
   `enabled=false`, `withdrawStatus=true`
7. 로그인 이중 방어 — `CustomAuthenticationProvider`에서 `withdrawStatus`면 `DisabledException`

알림은 보내지 않음(FCM 토큰 삭제로 수신 불가). 프론트: `myPage.vue` 하단 "회원 탈퇴" 모달,
공개 안내 페이지 `/account-delete`(Google Play 계정 삭제 URL) — 정책 바꾸면 두 곳 문구도 같이 수정.

## Apple 로그인 (2026-09-30)

- **iOS 앱**: `window.__TTWIJANG_NATIVE_APPLE__`(webview_screen.dart가 iOS에서만 주입) → `callHandler('appleSignIn')`으로 네이티브 창
  → `{idToken, code}` → `/oauth/apple/login`. aud = 번들 ID `kr.ttwijang.app`
- **웹·안드로이드**: `appleid.apple.com/auth/authorize`(response_mode=fragment, scope 없음) → `/login#code&id_token` → 같은 API.
  aud = Services ID `VUE_APP_APPLE_CLIENT_ID`(`kr.ttwijang.web`)
- 허용 aud 목록: `AppleTokenVerifier.AUDIENCES`. **Services ID는 반드시 iOS 앱과 같은 팀(782736C298)·같은 그룹** — 팀이 다르면 같은 사람의 sub가 달라져 계정이 둘로 갈림

## Apple 서버 알림 (`AppleNotificationController`, 2026-09-30)

`POST /api/client/apple/notifications` — Apple Developer의 Sign in with Apple "Server-to-Server Notification Endpoint"에
`https://ttwijang.kr/api/client/apple/notifications`로 등록. 본문 `{"payload": JWT}`를 `AppleTokenVerifier`(Apple JWKS로
RS256 서명 + iss + aud(`unids.ttwijang` / `kr.ttwijang.app`) 검증)로 확인 후 `events.type`별 처리:

| type | 처리 |
|------|------|
| `account-delete` | `withdrawByAppleAccountDelete` — 위 탈퇴 흐름 그대로(사유 "Apple 계정 삭제"). **팀 운영자면 탈퇴 건너뛰고 로그아웃만 + WARN 로그** |
| `consent-revoked` | `logoutByAppleConsentRevoked` — OAuth 토큰만 삭제(재로그인 시 같은 계정) |
| `email-disabled/enabled` | 처리 없음 |

서명 실패만 400, 나머지는 200(2xx 아니면 Apple이 재시도).

## SMS 인증은 서버가 확인한다 (2026-12-04)

`SmsService.verifyCode` 성공 시 Redis `SMS_VERIFIED:{번호}`(30분)를 남기고, 아래 API는 `assertVerified`로 직접 확인한다.
예전엔 화면의 "인증완료" 상태만 믿어서 API를 바로 호출하면 인증 없이 통과했다 — **이메일+번호만 알면 남의 비밀번호를 재설정**할 수 있었다.

| API | 처리 |
|-----|------|
| `join`, `completeSocialProfile` | 인증 확인 → 가입 후 `consumeVerified` |
| `find-email` | 인증 확인(소진 안 함) |
| `password/reset-request` | 인증 확인 + 소진 후 재설정 토큰 발급 |
| `updateInfo` 번호 변경 | 새 번호 중복 확인 + 인증 확인 → 저장 후 소진 |

인증번호 오입력은 5회까지(`SMS_ATTEMPT:{번호}`), 넘으면 그 인증번호 폐기. 번호 키는 하이픈 제거 기준.

## 내 정보 수정 (`updateInfo`, 2026-12-04)

MapStruct 전체 덮어쓰기(`updateDtoToEntity`)를 쓰지 않고 **보낸 항목만** 바꾼다. 예전엔 프로필 수정 화면이 보내지 않는
주소·좌표가 null로, 마케팅 동의가 false로 지워졌고, `point`를 사용자가 임의 값으로 바꿀 수 있었다.
email·userId·비밀번호·point는 이 API로 못 바꾼다. `update.marketingStatus`는 `Boolean`(null이면 유지).
가입 시 카카오 좌표 조회 실패(null·통신 오류)는 가입을 막지 않는다.

## 2026-12-04 기타 점검에서 바꾼 규칙

- **SMS 발송 제한**(`SmsService.sendVerificationCode`): 같은 번호 50초 간격, 하루 10회(Redis `SMS_COOLDOWN:`, `SMS_DAILY:`). 비로그인 공개 API라 무제한 발송(문자 비용·문자 폭탄)이 가능했다. 인증번호는 운영 로그에 남기지 않음(테스트 모드에서만).
- **로그인 계정별 실패 제한**: IP 기준(5회)에 더해 계정 기준 10회/1시간(`LoginAttemptService`, 키 `account:{userId}`). IP 기준만으론 `X-Forwarded-For`를 바꿔 우회 가능했다. 성공 시 계정 카운트 초기화.
- **비활성화(`enabled=false`) 계정 로그인 차단**: 일반·소셜 로그인 모두. 관리자가 비활성화하면 기존 토큰도 삭제(`UserService.setEnabled`). 예전엔 enabled를 아무 데서도 확인하지 않았다.
- **소셜 로그인 이메일 자동 연결 제거**(`CustomAuthenticationProvider.registerUser`): 같은 이메일의 기존 계정에 소셜 정보를 붙이던 로직 삭제 — 소셜 이메일은 본인 확인이 안 된 값일 수 있어 계정 탈취가 가능했고, 연결된 계정은 비밀번호 로그인까지 막혔다. 이메일이 겹치면 플레이스홀더 이메일로 별도 계정 생성.
- **관리자 회원 삭제 = 탈퇴 익명화**: `UserService.delete`가 행을 지우던 것을 `ClientUserService.withdrawByAdmin`(회원 탈퇴와 같은 `withdrawUser`)으로 변경 — 캐시·결제 기록 보존, 팀 정리·구독 해지·토큰 삭제. 팀 운영자는 위임 전 거절.
- **`User.userPassword`에 `@JsonIgnore`**: `/api/me`가 인증 객체를 그대로 직렬화해 비밀번호 해시가 응답에 나갔다.

- `updateInfo` 휴대폰 번호는 하이픈을 뺀 숫자로 비교·저장 — 형식 차이만으로 "번호 변경"이 되어 매번 재인증을 요구하지 않게(2026-12-04).

## 비밀번호 재설정 플로우

```
0. /api/client/sms/send → /api/client/sms/verify (서버에 인증 표시)
1. requestPasswordReset(email, phoneNumber) → 인증 확인·소진 후 UUID 토큰 반환 (30분 유효)
2. resetPassword(resetToken, newPassword) → 비밀번호 변경 + 기존 액세스·리프레시 토큰 무효화
```

**주의**: 재설정 토큰을 **in-memory Map**에 저장 중 — 서버 재시작 시 초기화됨.

## 미완성 기능 (TODO)

- [ ] 회원 탈퇴 시 앞으로 있을 매치·게스트 신청은 그대로 남는다(참가비는 캐시 소멸에 포함돼 동의받음) — 신청 자동 취소 여부 결정 필요
- [ ] 카카오 REST API 키가 `ClientUserService.findLatLon`에 하드코딩 — 설정 파일로 이동 권장
- [ ] 비밀번호 재설정 토큰 저장소를 **Redis**로 교체 (`resetTokenStore = new HashMap<>()` 부분)
- [x] 탈퇴 시 `WithdrawHistory` 저장
- [x] 소프트 삭제(익명화) 적용 — 미션/챌린지 삭제 코드는 이 프로젝트에 없는 기능이라 제거
- [ ] 관리자 유저 목록에서 탈퇴 회원(`withdrawStatus=true`) 구분 표시/필터
- [x] Apple 로그인 id_token 서명 검증 — `CustomAuthenticationProvider`가 `AppleTokenVerifier.verify`로 서명·iss·aud·exp 확인(이전엔 Base64 디코드만 해서 위조 토큰으로 타인 로그인 가능했음). `AppleApi.token`의 aud/exp 체크는 사전 체크일 뿐, 실제 검증은 Provider에서
- [ ] 앱 내 탈퇴 시 Apple `/auth/revoke` 호출(App Store 심사 5.1.1(v)) — 현재 Apple refresh token을 저장하지 않아 불가, 로그인 시 code→token 교환부터 필요

## 외부 연동

- **Kakao Local API**: 주소 → 위경도 변환 (`findLatLon`)
  - `UserService`와 `ClientUserService` 양쪽에 중복 구현됨 — 공통 유틸로 추출 고려
- **OAuth2 TokenStore**: 탈퇴/정보수정 후 기존 세션 토큰 무효화

## MapStruct 매퍼

- `UserMapper` — 관리자용 DTO 변환
- `ClientUserMapper` — 일반 사용자 DTO 변환
