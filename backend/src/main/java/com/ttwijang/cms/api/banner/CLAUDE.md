# Banner 도메인

## 권한 규칙
- 관리자 API(`BannerController`, `/api/banner`): 목록(GET)·등록(POST)·수정(PUT /{uid})·삭제(DELETE /{uid}) 모두 `@PreAuthorize("hasRole('ROLE_ADMIN')")` (2026-12-04).
  예전엔 권한 확인이 없어 로그인 없이도 메인 배너를 만들고 바꾸고 지울 수 있었다(경로가 permitAll이라 URL 규칙으로는 안 막힘).
- 앱 노출용 공개 조회 API는 그대로 공개.

- 등록·수정 시 노출 시작일 ≤ 종료일 검증(2026-12-04) — 예전엔 저장은 되고 영영 노출되지 않았다.

## 관련 엔티티
- Banner

## 미완성 기능 (TODO)
- [ ] client `api/banner.ts`에 쓰이지 않는 등록·수정·삭제 함수가 남아 있음(관리자 권한 없으면 403) — 정리 가능
