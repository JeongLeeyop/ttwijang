# Manner 도메인

## 비즈니스 규칙
- 매너 평가는 **리그 경기(LeagueMatch)만** 지원 — 일반 매치(FutsalMatch) UID로 요청하면 거절
- 경기 상태 `COMPLETED`에서만 평가 가능
- 평가자는 그 경기에 `APPROVED`로 참가 신청한 선수(`LeagueMatchApplication`)여야 함
- **평가 대상은 그 경기의 상대팀만**(2026-12-03) — 평가자의 신청 팀(`application.teamUid`) 반대편 팀.
  예전엔 대상 팀 확인이 없어 경기와 무관한 팀·자기 팀을 평가할 수 있었고, 중복 확인이 (경기, 평가자, 대상 팀) 단위라 여러 팀에 반복 가능했다.
- 같은 경기·같은 대상 팀은 한 번만. 경기 행을 `LeagueMatchRepository.findByUidForUpdate`로 잠가 연타 중복 저장을 막는다(DB UNIQUE 없음)
- 점수 1~5 (`@Min/@Max`)
- 저장 후 `Team.mannerScore` = 그 팀이 받은 전체 평가 평균(소수 둘째 자리)

## 관련 엔티티
- MannerRating (`manner_rating`: rater_uid, target_uid, match_uid, target_type=TEAM, score, comment)
- LeagueMatch, LeagueMatchApplication, Team

## 주요 서비스 메서드
| 메서드 | 설명 |
|--------|------|
| `rateTeam` | 상대팀 매너 평가 저장 + 팀 평균 갱신 |
| `getTeamScore` | 팀 평균 매너 점수·평가 수 |

## 미완성 기능 (TODO)
- [ ] `LeagueTeam.mannerScore`(리그 순위표의 매너 점수)는 어디서도 갱신되지 않아 항상 0 — 리그별 매너 점수로 쓸지, `Team.mannerScore`를 보여줄지 결정 필요
- [ ] 일반 매치 매너 평가 — 현재 미지원(서비스에서 거절)
