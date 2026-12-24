# Participant 도메인 — 경기 참여자 연락처 (2026-12-10)

## 개요
경기를 운영하는 팀의 운영진이 참여자 명단에서 사람을 누르면 연락처·간단 정보를 본다.
`GET /api/participant-contact?type=GUEST|MATCH|LEAGUE&refUid=..&userUid=..` → 이름·휴대폰·성별·나이(만)·참여 구분·포지션(게스트)

## 권한 규칙 (ParticipantContactService)
- 운영진 = 팀 `ownerUid` 또는 APPROVED 상태의 OWNER·MANAGER 역할 팀원
- GUEST(refUid=게스트 모집 uid): 모집 팀 운영진 → APPROVED 게스트 + 연결 매치의 APPROVED 신청자
- MATCH(refUid=futsal_match uid): 주최 팀 운영진 → APPROVED 매치 신청자 + 연결 게스트 모집의 APPROVED 게스트
- LEAGUE(refUid=league_match uid): 홈·원정 팀 운영진 → **자기 팀 소속** APPROVED 참가자만. 상대 팀 선수는 거절
- 취소·거절된 신청자, 참여하지 않은 사람은 거절 → 신청을 취소하면 더 이상 조회 불가
- 로그인 없으면 401 (`SecurityConfig`가 permitAll이라 컨트롤러에서 직접 확인)

## 개인정보 근거
- 회원가입 "개인정보 제3자 제공 동의(필수)" + 개인정보처리방침 4항에 "경기를 운영하는 팀의 운영자·매니저" 제공 항목 추가
- 가입 전에 동의한 기존 회원을 위해 게스트·매치·리그 경기 **신청 확인창**에 제공 안내 문구(`matchDetail.vue` contactNotice)

## 화면
- `matchDetail.vue`: 운영진(`isTeamOwner`)에게 "참여자를 누르면 연락처…" 안내, 누를 수 있는 참여자 테두리 강조, 다이얼로그(전화·문자 버튼)
- 게스트 상세 응답에 `isTeamOwner` 추가(GuestService.getRecruitmentDetail)
