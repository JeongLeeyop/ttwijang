# Notification 도메인

## 개요

사용자에게 인앱 알림을 저장하고 조회하는 CRUD 도메인.
**DB 저장 + FCM 푸시 발송을 함께 처리함** (2026-08). `createNotification()` 호출 시
DB에 저장한 뒤 `FirebasePushService.sendToUser()`로 등록된 기기에 푸시도 함께 발송.
푸시 발송은 best-effort — 실패해도 예외를 던지지 않고 DB 알림 저장에는 영향 없음.

## FCM 연동 구조

```
NotificationService.createNotification()
  → DB에 Notification 저장
  → FirebasePushService.sendToUser(userUid, title, content, data)
      → UserFcmTokenRepository로 사용자의 등록된 토큰 조회
      → FirebaseMessaging.send()로 발송
      → UNREGISTERED/INVALID_ARGUMENT 에러 시 해당 토큰 자동 삭제
```

- `FirebaseConfig`(`config` 패키지) — 앱 구동 시 서비스 계정 키로 `FirebaseApp` 초기화. 키 파일이
  없으면 ERROR 로그만 남기고 푸시 기능만 비활성화(앱 자체는 정상 구동).
  - 키 탐색: `firebase.credentials-path`(운영: `/home/ttwijang/firebase-service-account.json`) → classpath
    → **jar에 포함된 `*firebase-adminsdk*.json`** (2026-09-30 추가). 운영에 외부 키가 없어 "알림은 오는데 푸시는
    안 오는" 문제가 있었음 — 키는 gitignore라 로컬 빌드 jar에만 들어감(CI 빌드면 외부 키 필수)
- **알림 = 푸시**: 모든 알림은 `createNotification()` 한 곳을 거침. 다른 곳에서 `notificationRepository.save`로
  직접 알림을 만들지 말 것(푸시가 빠짐)
- `ClientUserController`의 `POST/DELETE /api/client/user/fcm-token` — 안드로이드/iOS 앱이 로그인 후
  토큰을 등록하고, 로그아웃 시 삭제하는 엔드포인트. `UserFcmTokenService`가 실제 저장/삭제 처리.
- `UserFcmToken`(`api/user/dto` 패키지, PK=userUid) — **계정당 토큰 1개만 저장**. 같은 계정으로
  안드로이드+iPhone 동시 로그인 시 나중에 등록된 기기만 푸시를 받음(멀티 디바이스 미지원).
- 프론트 `client/src/utils/nativeBridge.ts` — Flutter 앱(`app/`)이 `window.dispatchEvent(new
  CustomEvent('nativeFcmToken', { detail: token }))`으로 넘긴 토큰을 받아 로그인 상태일 때 백엔드에 등록.
  로그인 전에 토큰이 먼저 도착하면 보관해뒀다가 `UserModule.GetUserInfo()` 성공 시 재전송.

## 알림 타입 (NotificationType)

현재 확인된 타입:
- `MATCH` — 매치 관련 알림 (경기 종료 후 매너 평가 요청 등)

## createNotification() 파라미터

```java
createNotification(
    userUid,        // 수신자
    type,           // NotificationType
    title,          // 알림 제목
    content,        // 알림 내용
    referenceUid,   // 연관 데이터 UID (matchUid 등)
    referenceType,  // 연관 데이터 타입 ("MATCH" 등 문자열)
    actionUrl       // 프론트엔드 이동 경로 (e.g. "/match-detail/{uid}?type=match")
)
```

## 주요 서비스 메서드

| 메서드 | 설명 |
|--------|------|
| `createNotification()` | 알림 생성 (다른 도메인 서비스에서 직접 호출) |
| `getNotifications()` | 사용자 알림 목록 (생성일 내림차순 페이지네이션) |
| `getUnreadCount()` | 읽지 않은 알림 개수 |
| `markAsRead()` | 단건 읽음 처리 (`readDate` 기록) |
| `markAllAsRead()` | 전체 읽음 처리 |
| `deleteNotification()` | 알림 삭제 (본인 소유 확인 후) |

## 현재 발송 시점

- **매치 종료** (`MatchService.completeMatch()`) → 매너 평가 요청 알림
  - 홈팀 멤버 전원에게 발송
  - 게스트 참여자에게 발송
  - 상대팀 멤버 발송은 주석 처리됨 (미결)

## 미완성 기능 (TODO)

- [ ] 상대팀 멤버에게 매너 평가 알림 발송 (`MatchService` 주석 처리된 코드 활성화)
- [ ] 팀 가입 신청/승인/거절 알림
- [ ] 게스트 신청 알림
- [ ] `UserFcmToken` 멀티 디바이스 지원 (현재 계정당 1개, PK=userUid라 여러 기기 동시 등록 불가)

## 주의사항

`createNotification()`은 `@Transactional` 없이 직접 save — 호출하는 쪽의 트랜잭션에 참여합니다.
