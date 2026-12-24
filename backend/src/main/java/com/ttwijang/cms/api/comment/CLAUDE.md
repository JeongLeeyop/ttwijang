# Comment 도메인

## 비즈니스 규칙
- 앱 댓글(`CommentService.add(dto, SinghaUser)`): 로그인 필수. **팀 게시글 댓글은 그 팀 운영자·APPROVED·LEAVE_PENDING 팀원만**(2026-12-04).
- 작성자명은 **실명 고정**, 수정으로 바꿀 수 없음(2026-12-04, 예전엔 `writer`를 보내 사칭 가능).
- 수정·삭제(`clientUpdate`/`clientDelete`)는 작성자 또는 관리자만.

## 관련 엔티티
- Comment, Post

## 미완성 기능 (TODO)
- [ ] 관리자용 `add(dto, UserDetails)`의 viewOrder 계산이 `comment.getViewOrder()+1`(조회한 최신 댓글이 아님) — 앱 경로와 다름, 관리자 화면에서 순서가 어긋날 수 있음
