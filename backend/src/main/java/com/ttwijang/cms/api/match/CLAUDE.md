# Match 도메인

## 엔티티: FutsalMatch

팀 안에서 진행하는 친선경기(FRIENDLY)·자체경기(FREE)를 관리합니다.

> **2026-12-12 정의 변경**: 친선·자체 모두 팀 내부 경기. 다른 팀은 신청 불가(`applyToMatch`가 주최 팀 소속만 받음),
> 홈 화면에도 내 팀 매치만 나온다. 외부 인원은 게스트 모집으로. `guestTeamUid`·`MATCHED`(정원 차면 매칭 성사)는
> 예전 '팀 vs 팀' 정의의 잔재 — 친선은 팀당 1건만 신청 가능해서 사실상 MATCHED가 되지 않는다(TODO 참고).

## 매치 타입 (MatchType)

| 타입 | 설명 |
|------|------|
| `FRIENDLY` | 팀 내 친선경기(팀 당 참가비, 팀당 신청 1건) — 코드상 정원이 차면 MATCHED지만 사실상 도달 불가 |
| `LEAGUE` | 리그 경기 (별도 League 도메인과 연계) |

## 매치 상태 흐름 (FutsalMatchStatus)

```
RECRUITING → MATCHED → COMPLETED
           ↘ CANCELLED
```

## 포맷별 최대 인원 (양 팀 합산)

```java
FORMAT_MAX_PLAYERS = {
    "4vs4" / "FOUR_VS_FOUR" → 8명,
    "5vs5" / "FIVE_VS_FIVE" → 10명,
    "6vs6" / "SIX_VS_SIX"  → 12명,
    "7vs7" / "SEVEN_VS_SEVEN" → 14명
}
```

## 매치 신청 (`applyMatch`)

1. 상태 `RECRUITING` 확인
2. 정원 초과 확인
3. 참가비(`fee`) > 0이면 `CashService.use()`로 자동 차감
4. FRIENDLY 타입: `guestTeamUid` 설정 + 정원 차면 `MATCHED`로 전환

**동시성**(2026-12-01): `applyMatch`·`cancelMyApplication`은 매치 행을 `findByUidForUpdate`로 **트랜잭션 첫 조회로** 잠근다
(`cancelMatch`와 같은 잠금, 순서 매치 → 지갑). 잠금이 없을 땐 동시 신청이 정원·중복 확인을 함께 통과하고, 매치 취소와 엇갈린 신청은
참가비만 빠져나갔으며, 신청 취소 연타는 두 번 환불됐다. 잠금 뒤의 일반 조회가 최신 커밋을 보려면 잠금이 첫 조회여야 한다(REPEATABLE READ 스냅샷).

**신청 검증 추가**(2026-12-03):
- 경기 시작 시각(`matchDate + matchTime`, 시간 없으면 그날 23:59:59)이 지났으면 거절
- 신청 팀(`applicantTeamUid`)은 본인이 운영자이거나 APPROVED/LEAVE_PENDING으로 소속된 팀이어야 함 — 예전엔 아무 팀 UID나 받았다
- 같은 사용자의 APPROVED 신청이 있으면 거절(사용자 기준)
- 팀 기준 중복 확인(팀당 한 건)은 **친선경기(FRIENDLY, 팀 당 참가비)만**. 자유 경기(FREE, 개인 당)는 같은 팀 여러 명이 신청한다 — 예전엔 자유 경기도 팀 기준이라 한 팀에서 한 명만 참가할 수 있었다
- 친선경기 `guestTeamUid`는 **비어 있을 때 주최팀이 아닌 첫 신청 팀**으로만 정한다 — 예전엔 신청마다 덮어써서 주최팀 팀원이 신청하면 상대팀이 주최팀으로 바뀌었다

**주의**: 팀 운영자 확인·자기 팀 신청 방지는 여전히 주석 처리(의도적 미결). 친선경기 정원은 신청 건수(팀당 1건)를
`FORMAT_MAX_PLAYERS`(인원 수)와 비교해서 상대팀 1팀이 신청해도 MATCHED가 되지 않는다 — 친선경기 정원 의미 결정 필요(TODO)

## 매치 신청 취소 (`cancelMyApplication`) 후 상태 (2026-12-03)

- `MATCHED`였으면 `RECRUITING`으로 되돌린다(빈자리 재모집). 예전엔 MATCHED로 남아 아무도 신청할 수 없었다
- 친선경기 상대팀의 APPROVED 신청이 하나도 안 남으면 `guestTeamUid`를 비운다

## 매치 수정 (`updateMatch`)

- 매치 행을 `findByUidForUpdate`로 잠근다(신청과 직렬화)
- 이미 APPROVED 신청 수보다 정원이 작은 방식(`matchFormat`)으로는 바꿀 수 없다(2026-12-03)

## 매치 종료 (`completeMatch`)

- 호스트팀 운영자 또는 APPROVED MANAGER/OWNER 역할이 종료 가능(2026-12-03 — 예전엔 서버가 운영자만 받아 화면에 버튼이 보이는 MANAGER는 실패했다)
- 스코어 입력을 위임받은 참석자도 종료 가능(경기 시작 후, 2026-12-15) — 아래 '스코어 입력 권한 위임' 참고
- 일반 매치는 매너 평가 미지원(`MannerRatingService`가 거절) — 종료 시 매너 평가 알림도 없다

## 스코어 입력 권한 위임 (2026-12-15)

- `FutsalMatch.scoreDelegateUid` — 주최 팀 운영진(`isHostManager`)이 경기마다 **팀 신청자(APPROVED MatchApplication) 중 1명**에게 맡긴다. 게스트(GuestApplication) 제외.
- `PUT /api/match/{uid}/score-delegate` (빈 값이면 해제) — 새로 맡은 사람에게 "스코어 입력 권한을 받았습니다" 알림
- `PUT /api/match/{uid}/score` — 운영진 또는 위임받은 사람. **경기 시작 후에만**, 취소된 경기 불가. 상태는 안 바꾼다.
- **위임받은 사람도 `completeMatch`로 경기종료 가능**(2026-12-15 사용자 결정) — 단 경기 시작 후에만(운영진은 기존대로 언제든).
  종료되면 정산 대상이 된다. `completeMatch`는 이제 `findByUidForUpdate`로 잠가 `cancelMatch`와 직렬화하고, 점수 0~99만 받는다.
  화면의 종료 버튼은 경기 끝 시각 이후 운영진 또는 `canEditScore`에게 보이고, 종료 모달은 이미 입력된 스코어를 채워 둔다.
- 위임받은 사람이 신청을 취소하면 권한도 없다(매번 APPROVED 확인, 상세 응답의 `scoreDelegateUid`도 null).
- 상세 응답: `scoreDelegateUid`·`scoreDelegateName`·`canEditScore`, 참여자 `guest` 여부. `isTeamOwner`는 이제 APPROVED 소속만.
- 스코어 입력 알림 스케줄러는 위임받은 사람에게도 보낸다(단, 아래 TODO처럼 지금은 대상 매치가 없다).

## 자동 종료 안 함 / 화면 종료 표시 (2026-12-11)

- 시간이 지나도 서버 상태는 바뀌지 않는다 — 정산이 `COMPLETED` 매치만 대상으로 잡아서, 자동 종료하면 무산된 경기도
  정산금이 나가고(참가자 환불과 이중 지출) 회사가 떠안는다. 종료는 운영진이 '경기종료'로 한다.
- 화면은 경기 끝 시각(시작 + `durationHours`, 없으면 시작 시각)이 지나면 "경기종료"로 표시하고, 운영진 종료 버튼도 그때 켠다.
  목록 응답(`ListResponse`)에도 `durationHours`를 내려준다.

## 매치 설정 (`PUT /api/match/admin/config`)

- `@PreAuthorize("hasRole('ROLE_ADMIN')")` 필수(2026-12-03 추가). `SecurityConfig`가 `anyRequest().permitAll()`이고
  `ResourceServerConfig`도 `/api/admin/**`만 다뤄서, 이 경로는 로그인 없이도 취소 기한을 바꿀 수 있었다

## 권한 확인 패턴

```java
// 운영자 또는 MANAGER 역할 허용 (MatchService.toDetailResponse 참고)
boolean isTeamOwner = hostTeam.getOwnerUid().equals(currentUserUid)
    || teamMemberRepository.findByTeamUidAndUserUid(...)
        .map(m -> m.getRole() == MANAGER || m.getRole() == OWNER)
        .orElse(false);
```

## 참여자 목록 구성

매치 상세 조회 시 참여자 = **팀 신청자(MatchApplication)** + **게스트 신청자(GuestApplication)**를 합산하여 반환합니다.

## 지역 조회 패턴

```java
// "시도 시군구" 문자열을 split(" ", 2)로 파싱
// regionCode 사용 시: sigungu만으로 조회하는 별도 메서드 사용
getMatchListBySigungu() / getMatchesByDateRangeBySigungu()
```

## 매치 취소 (`cancelMatch`)

- 호스트팀 운영자만 취소 가능
- **이미 정산서에 담긴 매치는 취소 불가**(2026-11-17) — 취소하면 참가자는 환불받는데 정산 집계는 취소된 매치의 환불을
  상계하지 않아(`SettlementRepository.MATCH_ELIGIBLE`) 팀이 받은 정산금을 회사가 떠안았다. 판단은 `FutsalMatchRepository.countSettledItems`.
  정산 전이면 "완료" 상태여도 취소 가능(경기 전에 미리 종료했는데 경기가 무산된 경우). 이미 취소된 매치 재취소도 거절.
  - 매치 행을 `findByUidForUpdate`(쓰기 잠금)로 읽는다. 정산서 생성(INSERT…SELECT)이 이 행을 공유 잠금으로 읽어서
    둘이 동시에 실행돼도 순서가 보장된다(로컬 MySQL REPEATABLE-READ에서 잠금 대기 확인). 격리수준을 READ COMMITTED로 바꾸면 이 보장이 깨진다.
  - 정산된 매치를 꼭 취소해야 하면 관리자 처리 — TODO 참고
- `completeMatch`: 취소된 매치는 종료 불가. 경기일 전 종료는 허용(정산은 경기일 + 유예 이후에만 담기므로 돈 문제 없음)
- 팀 신청자(MatchApplication): 참가비 환불 + "매치가 취소되었습니다" 알림 + 상태 `CANCELLED`
- 연동된 `GuestRecruitment`이 `RECRUITING` 상태면 `GuestService.cancelRecruitmentForMatch()`로 동시 취소
  - 게스트 신청자별 참가비 환불 + "게스트 모집이 취소되었습니다" 알림 (매치 취소 알림과 별개)
  - `GuestRecruitment.status` → `CANCELLED`로 변경 (팀 페이지 게스트 모집 탭 뱃지에 반영됨)

## 관련 도메인 의존성

- `CashService` — 참가비 차감
- `NotificationService` — 매너 평가 알림 발송
- `GuestRecruitment` / `GuestApplication` — 게스트 모집 (guest 도메인). `MatchService`가 `GuestService`를 주입받아 매치 취소 시 게스트 모집 연쇄 취소를 위임함 (단방향 의존성, `GuestService`는 `MatchService`를 정적 메서드 호출로만 참조하므로 순환 없음)
- `MannerRating` — 매너 점수 기록 여부 확인 (manner 도메인)

## 참가비 환불 금액 = USE − REFUND (2026-10)

`cancelMyApplication`/`cancelMatch`의 환불액은 `netPaidByUser`(사용자별 USE 합계 − REFUND 합계)로 계산한다.
신청 취소 후 재신청이 허용되므로(`applyMatch`: CANCELLED/REJECTED 재신청 허용) USE 행이 여러 개 생기는데,
예전처럼 USE만 더하면 **이미 환불받은 회차까지 또 환불**됐다(1만 원 참가비 → 두 번째 취소에서 2만 원 환불).
정산(`SettlementRepository.MATCH_REFUND_SELECT`)도 같은 이유로 REFUND를 음수로 상계한다 — 두 곳을 같이 유지할 것.

## 매치 수정 제한 (2026-12-04)
- `updateMatch`: 신청자(APPROVED)가 있으면 **참가비 변경 불가**(먼저 낸 사람과 금액이 달라짐), 경기 일시는 **현재 이후로만** 변경 가능.

## 미완성 기능 (TODO)

- [ ] 친선경기 정원 의미 — 팀당 1건 신청인데 정원을 인원 수(예: 5vs5=10)로 비교해 상대팀이 와도 MATCHED가 안 됨. "상대팀 1팀 = 성사"로 할지 결정 필요

- [ ] (보류, 2026-11-17 사용자 결정) **송금 완료된** 정산서에 담긴 매치의 취소 — 환불 + 팀 다음 정산에서 차감(마이너스 이월).
  지금은 운영자 취소가 막혀 있고 관리자 경로도 없음. 지급 전 정산서(지급 대기·실패·지급일 전 송금 예정)는 관리자가
  정산서 취소(필요하면 지급 취소 먼저) → 매치 취소 → 정산서 재생성으로 처리할 수 있다.
- [ ] (2026-12-12) 팀 내 경기로 정의가 바뀌어 `MATCHED`·`guestTeamUid`가 의미 없음. 스코어 입력 알림(`findMatchesNeedingScoreReminder`)이
  MATCHED/IN_PROGRESS만 대상이라 **현재 어떤 매치에도 알림이 가지 않는다** — 종료·취소 안 된 매치 전체로 넓힐지 결정 필요.
