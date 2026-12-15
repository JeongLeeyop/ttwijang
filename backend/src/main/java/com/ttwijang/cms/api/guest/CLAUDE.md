# Guest 도메인

## 개요

팀이 경기에서 부족한 인원을 채우기 위해 **게스트(개인 사용자)를 모집**하는 기능.
Match 도메인의 FutsalMatch와 연계되지만, 독립적으로도 생성 가능합니다.

## 관련 엔티티

| 엔티티 | 역할 |
|--------|------|
| `GuestRecruitment` | 팀이 올리는 게스트 모집 공고 |
| `GuestApplication` | 개인 사용자의 게스트 신청 |

## 모집 상태 흐름 (RecruitmentStatus)

```
RECRUITING → COMPLETED (currentGuests >= maxGuests 시 자동)
           → CANCELLED  (팀 운영자가 취소 / 연동된 매치가 취소되어 연쇄 취소)
```

## 게스트 모집 취소

- `cancelRecruitment(recruitmentUid, userUid)`: 팀 운영자가 직접 취소 (권한 검증 O)
- `cancelRecruitmentForMatch(recruitment)`: `MatchService.cancelMatch()`에서 매치 취소 시 호출 (권한 검증 X, 매치 취소 쪽에서 이미 검증됨).
  **CANCELLED가 아니면 모두 취소**(2026-12-01) — 예전엔 RECRUITING만 취소해서, 정원이 찬(COMPLETED) 모집의 게스트는 매치가 취소돼도 참가비를 돌려받지 못했다.
- 공통 로직(`doCancelRecruitment`): 승인된 게스트 신청자 참가비 환불 + "게스트 모집이 취소되었습니다" 알림 + `GuestApplication`/`GuestRecruitment` 상태를 `CANCELLED`로 변경

## 게스트 신청 취소 — 신청자 본인 (2026-12-09)

- `cancelMyApplication(recruitmentUid, userUid)` / `POST /api/guest/{recruitmentUid}/cancel-application`
- 기한: 매치 신청 취소와 같은 `MatchConfig.cancelDaysBeforeMatch` — 경기일 > 오늘 + N일 일 때만(관리자 설정, 매치와 공용)
- 순납부액(USE − REFUND, `netPaidByUser`) 환불 → 캐시 내역 "게스트 신청 취소 환불 (구장)" (referenceType GUEST)
- 신청 CANCELLED, `currentGuests` −1, 모집이 COMPLETED(정원 마감)면 RECRUITING으로 복귀
- 모집 팀 운영자에게 알림 "게스트 신청이 취소되었습니다" (actionUrl `/match-detail/{recruitmentUid}?type=guest`)
- 재신청: `(recruitmentUid, userUid)` 유니크 제약이라 CANCELLED/REJECTED 행을 다시 APPROVED로 재사용. `alreadyApplied`는 APPROVED/PENDING만 true
- 모집 취소(`doCancelRecruitment`) 환불도 순납부액 기준 — 취소 후 재신청한 사람에게 이중 환불하지 않게
- 화면: 경기 상세(신청 완료 + 신청 취소 버튼), 신청 내역 "게스트" 탭. 게스트 모집의 COMPLETED는 "모집완료"(정원 마감)로 표시하고 경기 종료는 경기 날짜로 판단

## 경기 종료 표시·종료 버튼 (2026-12-11)

- 모집 상태에는 '경기 종료'가 없다. 화면은 **경기 끝 시각(경기일 + 시작 시간 + 연결 매치 `durationHours`)**이 지나면 "경기종료"로 보인다(`client/src/utils/matchTime.ts`).
- 상세 응답 `matchStatus` = 연결된 매치 상태. 모집 팀 운영진은 게스트 모집 화면에서도 끝 시각 이후 '경기종료' 버튼으로 연결 매치를 종료(`completeMatch`)할 수 있다.
- 연결 매치가 없는 모집은 종료 버튼이 없다(종료할 매치가 없음).

## 신청 상태 (ApplicationStatus)

- 신청 즉시 **APPROVED** (별도 승인 플로우 없음)
- `processApplication()`은 **PENDING 건만** 처리(2026-12-01) — 참가비를 낸 APPROVED 건을 거절하면 환불·인원 차감 없이 돈만 사라졌다.

## 동시성 (2026-12-01)

- `applyAsGuest`는 모집 행을 `findByUidForUpdate`로 첫 조회에서 잠근다 — 동시 신청의 정원 초과·이중 차감, 모집 취소와 엇갈린 신청의 환불 누락 방지.
- `doCancelRecruitment`는 모집을 `entityManager.refresh(.., PESSIMISTIC_WRITE)`로 다시 읽는다(호출부가 잠금 없이 읽은 객체라 그대로 쓰면 옛 상태).
  이미 CANCELLED면 거부 → 취소 연타로 두 번 환불되지 않는다. 잠금 순서: (매치 →) 모집 → 지갑.

## 핵심 비즈니스 규칙

- 모집 생성: **오늘부터 7일 이내** 경기만 가능 (`MAX_RECRUITMENT_DAYS = 7`)
- 중복 모집 방지: 같은 팀이 같은 매치(또는 같은 날짜)에 이미 RECRUITING/COMPLETED 모집 있으면 불가
- 자기 소속팀/운영팀의 게스트 모집에는 **신청 불가**
  - 팀 운영자(ownerUid) 확인
  - APPROVED 팀원 확인
- 참가비(`fee`) > 0 이면 신청 즉시 `CashService.use()`로 자동 차감
- `currentGuests` 도달 시 자동으로 `COMPLETED` 상태 전환

## 모집 성별·연령 코드 (2026-12-06)

- `genderType`: **0=남자, 1=여자, 2=무관** (Team과 같은 기준). 등록 화면(`GuestRecruit.vue`)이 2026-02부터 남자=1·여자=2·무관=0으로 보내 성별이 뒤바뀌어 저장됐다 → 화면 수정 + 기존 9건 데이터 보정.
- `ageGroups`: 비트마스크 10대=1, 20대=2, 30대=4, 40대=8, 50대 이상=16, **0=나이 무관**. 화면이 10·20·30…을 그대로 보냈었다.
- 상세 조회(`toDetailResponse`)는 값이 **null일 때만** 팀 값으로 대체한다. 예전엔 0(무관)도 팀 연령대로 바꿔 보여줬다.

## currentGuests 관리

`GuestRecruitment.currentGuests`는 직접 증가시킵니다:
- `applyAsGuest()`: 즉시 +1
- `processApplication()`: approved 시 +1

실제 카운트와 다를 수 있어 `toListResponse()`에서 DB 재집계:
```java
int actualCurrentGuests = applicationRepository.countByRecruitmentUidAndStatus(...APPROVED);
```

## 상세 응답의 모집 팀 정보 (2026-12-15)

- `teamRegion`·`teamHomeStadium`·`teamMemberCount`(APPROVED 팀원 수)·`teamAverageAge`(만 나이, 생일 있는 팀원만, 반올림)·
  `teamGenderType`·`teamAgeGroups`·`teamDescription` — 화면 '팀 정보' 칸. 모집 조건(`genderType`·`ageGroups`)과 별개.
- 참여자 `guest`(true=게스트 신청자, false=팀 신청자)·`profileImageUrl` — 화면이 팀원/게스트를 나눠 보여 준다.

## 참여자 목록 구성

게스트 모집 상세에서 참여자 = **팀 신청자(MatchApplication)** + **게스트 신청자(GuestApplication)** 합산.
Match 도메인과 동일한 방식.

## 도메인 의존성

- `CashService` — 참가비 차감
- `MatchService.getMaxPlayersByFormat()` — 매치 포맷별 최대 인원 계산
- `TeamRepository`, `TeamMemberRepository` — 소속팀 확인
- `MatchApplicationRepository` — 팀 참여자 명단 조회

## 지역 조회 패턴

Match 도메인과 동일:
- `"시도 시군구"` 문자열 split
- regionCode 사용 시 `*BySigungu()` 별도 메서드 호출
