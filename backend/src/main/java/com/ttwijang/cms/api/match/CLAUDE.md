# Match 도메인

## 엔티티: FutsalMatch

팀 간 친선경기 또는 게스트 모집 매치를 관리합니다.

## 매치 타입 (MatchType)

| 타입 | 설명 |
|------|------|
| `FRIENDLY` | 팀 vs 팀 친선경기 — 인원이 다 차면 자동으로 MATCHED 상태 전환 |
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

**주의**: 현재 코드에서 권한 검증(팀 운영자 확인, 자기 팀 신청 방지)이 주석 처리되어 있음 — 의도적 미결 상태

## 매치 종료 (`completeMatch`)

- 호스트팀 운영자 또는 MANAGER 역할이 종료 가능
- 종료 후 `sendMannerRatingNotifications()` 자동 실행
  - 홈팀 멤버 → 상대팀 매너 평가 알림
  - 게스트 참여자 → 홈팀 매너 평가 알림
  - 상대팀 멤버 알림은 현재 주석 처리됨 (미결)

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

## 미완성 기능 (TODO)

- [ ] (보류, 2026-11-17 사용자 결정) **송금 완료된** 정산서에 담긴 매치의 취소 — 환불 + 팀 다음 정산에서 차감(마이너스 이월).
  지금은 운영자 취소가 막혀 있고 관리자 경로도 없음. 지급 전 정산서(지급 대기·실패·지급일 전 송금 예정)는 관리자가
  정산서 취소(필요하면 지급 취소 먼저) → 매치 취소 → 정산서 재생성으로 처리할 수 있다.
