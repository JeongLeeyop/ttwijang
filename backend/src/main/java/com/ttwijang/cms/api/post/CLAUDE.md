# Post 도메인 (게시판 + 팀 커뮤니티)

## 비즈니스 규칙
- 게시판 글(`boardUid`)은 `Board.authRead/authWrite/authReply`(GUEST/MEMBER/MANAGER)로 권한 확인(`ClientPostService.authCheck`).
- 팀 커뮤니티 글(`teamUid`, boardUid 없음) — 2026-12-04:
  - 작성은 **그 팀 운영자 또는 APPROVED·LEAVE_PENDING 팀원만**(예전엔 로그인만 하면 아무 팀 게시판에 작성 가능).
  - **공지(`noticeStatus`) 지정은 운영자·매니저만** — 일반 팀원이 보내면 false로 저장, 수정 시엔 기존 값 유지.
  - 작성자명(`writer`)은 **실명 고정**, 수정으로 바꿀 수 없음(예전엔 클라이언트가 보낸 이름으로 사칭 가능).
- 수정·삭제는 작성자(`userUid`)·`ownerUid`·관리자만(`postAuthCheck`). 삭제는 소프트 삭제(`deleteStatus`) + 답글도 같이.

## 관련 엔티티
- Post, Board, PostLike, Comment

## 미완성 기능 (TODO)
- [ ] 팀 게시글 목록·상세 조회는 팀원 여부를 확인하지 않음(공개) — 비공개로 할지 결정 필요
- [ ] 팀 운영자가 팀원 글을 지우는 기능 없음(작성자·관리자만 삭제 가능)
