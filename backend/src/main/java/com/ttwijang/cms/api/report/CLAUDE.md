# Report 도메인 (게시글/댓글 신고 · 사용자 차단)

App Store 심사 가이드라인 1.2(사용자 생성 콘텐츠: 신고·차단 수단 필수) 대응으로 2026-10 추가.
대상 콘텐츠는 팀 커뮤니티 게시글(`Post`, teamUid 기반)과 댓글(`Comment`).

## 비즈니스 규칙
- 본인 글은 신고 불가, 본인은 차단 불가
- 같은 사용자가 같은 대상을 다시 신고하면 새로 저장하지 않음(차단 옵션은 그대로 적용)
- 신고 시 내용 스냅샷(`targetContent`)을 저장 — 작성자가 수정/삭제해도 관리자가 확인 가능
- **신고한 사람에게는 그 콘텐츠가 즉시 안 보임**, **차단한 사람의 글/댓글은 차단한 사람에게 안 보임**
  - 게시글: `PostQuery`(native SQL)의 NOT EXISTS 조건 — list/count 둘 다
  - 댓글: `ClientCommentController.list`가 `CommentSearch.excludeUserUids/excludeUids`를 채움
  - 관리자 게시판 조회(`CommentController`, 게시판 기반 Post 목록)에는 적용 안 함
- 관리자 처리 `REMOVED`: 게시글은 `deleteStatus=true`, 댓글은 실제 삭제. 같은 대상의 다른 PENDING 신고도 함께 닫음

## 관련 엔티티
- ContentReport, UserBlock (참조: Post, Comment, User)

## 상태 흐름
PENDING → REMOVED (관리자가 콘텐츠 삭제) / DISMISSED (기각)

## 권한 규칙
- 신고·차단·차단 해제·차단 목록: 로그인 사용자 (`/api/client/report`, `/api/client/block`)
- 신고 목록·처리: 관리자(ROLE_ADMIN) (`/api/report`)

## 주요 서비스 메서드
| 메서드 | 설명 |
|--------|------|
| report | 신고 저장(+선택 시 작성자 차단) |
| block / unblock / blockedUsers | 차단 관리 |
| blockedUids / reportedTargetUids | 목록 필터용 UID 조회 |
| adminList / process | 관리자 신고 목록·처리 |

## 미완성 기능 (TODO)
- [ ] 신고 접수 시 관리자 알림 — 현재는 관리자가 목록을 직접 확인해야 함
