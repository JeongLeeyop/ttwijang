# League 도메인

## ⚠️ 핵심 개념 구분 — "리그 참가" vs "리그 경기 참가"

두 개념은 **완전히 다른 행위**이며 절대 혼동하면 안 됩니다.

### 1) 리그 참가 (League Participation)
- **주체**: 팀 OWNER
- **진입 경로**: 사용자 홈 배너 → 리그 참가 페이지
- **과금**: 최고관리자가 리그관리에서 설정한 `participationPoints` **유료 차감**
- **저장**: `LeagueTeam` 레코드 생성 — 해당 팀이 리그에 등록
- **API**: `POST /api/league/{leagueUid}/apply` (`LeagueService.applyToLeague`)

### 2) 리그 경기 참가 (League Match Participation)
- **주체**: 팀 회원 — 해당 LeagueMatch의 **homeTeam 또는 awayTeam의 APPROVED 멤버**만 신청 가능
- **진입 경로**: 매치 상세 페이지 (`/match-detail/{matchUid}?type=league&leagueUid=...`)
- **과금**: **무조건 무료** — 금액 설정 불가, 캐시 차감 없음
- **저장**: `LeagueMatchApplication` 레코드 — `status=APPROVED`로 즉시 승인
- **신청 시점**: LeagueMatch 상태 = `SCHEDULED` & `matchDate + matchTime`이 현재보다 미래
- **취소**: `match_config.cancelDaysBeforeMatch` N일 전까지 (매치 취소 정책과 공용)
- **중복 신청 방지**: 기존 APPROVED가 있으면 거부, CANCELLED가 있으면 같은 레코드를 APPROVED로 복원
- **API**:
  - `POST /api/league/match/{matchUid}/apply` — 신청
  - `POST /api/league/match/{matchUid}/cancel-application` — 취소
  - `GET /api/league/match/my-applications` — 내 신청 내역

> **마이페이지 > 신청 내역 > 리그 탭**은 "리그 참가"가 아닌 "**리그 경기 참가**" 내역을 표시합니다.

## 비즈니스 규칙

| 규칙 | 내용 |
|------|------|
| BR-04 | 지역별 리그 전환 지원 — sido/sigungu 복합 필터 또는 sigungu 단독 조회 |
| BR-11 | 리그 생성/수정/삭제 — **최고관리자 전용** |
| BR-12 | 리그 팀 추가/제거 — **최고관리자 전용** |
| BR-13 | 리그 참가는 유료 (`participationPoints`), 리그 경기 참가는 **무조건 무료** |

## 리그 상태 (LeagueStatus)

```
RECRUITING → IN_PROGRESS → COMPLETED
```

## 관련 엔티티

| 엔티티 | 역할 |
|--------|------|
| `League` | 리그 기본 정보 (기간, 지역, 최대 팀 수, `participationPoints`=리그 참가비) |
| `LeagueTeam` | **리그 참가** 기록 — 참가팀 + 전적 (wins/draws/losses/points/goalDifference) |
| `LeagueMatch` | 리그 경기 일정 및 결과 |
| `LeagueMatchApplication` | (신설 예정) **리그 경기 참가** 기록 — 팀 회원 개인이 특정 LeagueMatch에 참가 신청 |

## 순위 및 전적 자동 업데이트

`updateMatchResult()` 호출 시 `updateTeamStats()`가 자동으로 실행됩니다:
- 승: +3점, 무: +1점, 패: 0점
- 득실차(`goalDifference`) = `goalsFor - goalsAgainst`
- `ranking` 필드는 자동 갱신되지 않음 — `findByLeagueUidOrderByRanking()`의 정렬 기준

## 지역 조회 패턴

```java
// 시도 + 시군구 복합
findByRegionAndStatus(sido, sigungu, status, pageable)

// 시군구만 (regionCode 사용 시 — 도 없이)
findBySigunguAndStatus(sigungu, status, pageable)
```

## currentTeams 관리

`League.currentTeams`는 팀 추가/제거 시 직접 업데이트합니다 (`addTeamToLeague`, `removeTeamFromLeague`,
`TeamService.approveDeleteTeam` — 팀 삭제로 인한 리그 탈퇴 시에도 감소 처리).
최대 팀 수 초과 여부는 `currentTeams` 필드가 아니라 항상 `leagueTeamRepository.countByLeagueUidAndWithdrawnFalse()`
(withdrawn=true 팀 제외한 실제 카운트)로 재확인합니다 — `countByLeagueUid()`(withdrawn 포함 전체 카운트)를 쓰면
탈퇴한 팀 수만큼 최대 인원에 조기 도달한 것으로 오판해 신규 가입이 막히는 버그가 있었음 (2026-07 수정).

## 주요 서비스 메서드

| 메서드 | 설명 |
|--------|------|
| `createLeague` | 리그 생성 (BR-11, 관리자 전용) |
| `addTeamToLeague` | 팀 추가 + currentTeams 증가 (BR-12) |
| `removeTeamFromLeague` | 팀 제거 + currentTeams 감소 (BR-12) |
| `updateMatchResult` | 경기 결과 입력 + 전적 자동 갱신 |
| `getLeagueStandings` | 순위표 조회 (ranking 오름차순). withdrawn 팀은 제외하되, **팀 삭제(`Team.status=DELETED`)로 인한 자동 withdrawn 처리는 예외적으로 순위표에 노출**(`deleted=true` 플래그 포함) — 관리자가 리그에서 임의로 제거한(`removeTeamFromLeague`) 팀만 실제로 숨김 (2026-08 변경) |
| `getAllLeagueTeams` | `/league-teams` 페이지용 전체 리그 참가 팀 목록(지역/리그/키워드 필터). `getLeagueStandings`와 동일하게 삭제된 팀은 `deleted=true`로 노출, admin이 제거한 팀만 제외 (2026-08 변경) |
| `getLeagueStandingsByMonth` | **월별 순위표** — `LeagueTeam`의 누적 필드를 쓰지 않고, 해당 월에 `COMPLETED`된 `LeagueMatch`만으로 승/무/패/승점/득실차를 직접 재계산. 프론트(`LeagueStatusView.vue`)에서 달력 가운데 라벨을 눌러 "월별"↔"전체"(`getLeagueStandings`) 전환 가능 (2026-08 신설) |
| `getLeagueSchedule` | 월별 경기 일정 (year/month 없으면 현재 월) |
| `getUpcomingMatchesByRegion` | 지역별 다가오는 경기 조회 (전체 리그 통합) |
