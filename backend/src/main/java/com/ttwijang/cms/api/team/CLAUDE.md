# Team 도메인

## 비즈니스 규칙

| 규칙 | 내용 |
|------|------|
| BR-01 | 1계정 1팀 가입 제한 — APPROVED 상태 팀이 있으면 다른 팀 가입/신청 불가 |
| BR-02 | 1계정 1팀 생성 제한 — ACTIVE 상태 팀을 이미 생성했으면 추가 생성 불가 |

BR-01은 **신청 시, 승인 시** 두 번 모두 검증해야 합니다 (`processJoinRequest` 참고).

## 역할 (MemberRole)

| 역할 | 권한 |
|------|------|
| OWNER | 팀 생성자. 모든 관리 권한 (수정/삭제/가입 승인/위임) |
| MANAGER | 경기 종료 등 일부 관리 권한 (MatchService에서 확인) |
| MEMBER | 일반 팀원 |

## 멤버 상태 흐름 (MemberStatus)

```
가입 신청 → PENDING
운영자 승인 → APPROVED (무료 팀) / PAYMENT_PENDING (회비 있는 팀, 2026-08)
운영자 거절 → REJECTED
운영자 강제 탈퇴 → TeamMember 삭제 (kickMember, 정기결제 해지 + 알림)
초대 링크(inviteCode)로 가입 → 즉시 APPROVED (joinTeamByInviteCode, 회비 여부 무관)
PAYMENT_PENDING → APPROVED (정기결제 등록 완료 시 — TeamFeeBillingService.handleBillingReturn)
```

**PAYMENT_PENDING**(회비 있는 팀 전용): 운영자 승인은 됐지만 결제가 남아 아직 정식 멤버가
아님(`memberCount` 미반영, `getTeamMembers()` 목록에도 안 나옴). 본인이 `cancelJoinRequest()`로
취소 가능(PENDING과 동일하게 취급).

회비는 **가입비(`Team.joinFee`, 1회성 일반결제)**와 **월 회비(`Team.monthlyFee`, 정기결제)** 두 종류가
있고 각각 선택사항임. 둘 중 설정된 것이 하나라도 있으면 승인 시 PAYMENT_PENDING이 되고, 설정된 결제가
**모두** 완료돼야 APPROVED로 전환됨. 자세한 내용은 `api/teamfee/CLAUDE.md` 참고.

## 2026-12-04 검증에서 바꾼 규칙

- **공개 조회 응답 가리기**: `getTeamDetail`·`getTeamByCode`·`getMyTeam` 등은 보는 사람 기준(`toDetailResponse(team, viewerUid)`).
  `inviteCode`·팀 계좌·환불 계좌는 **운영자에게만**. 예전엔 비로그인 공개 API가 이 값들을 내려줘서 inviteCode로 승인·회비 없이 즉시 가입할 수 있었다
- **`POST /api/team/join/code/{teamCode}` 막음**: teamCode는 팀 페이지 주소로 공개되는 값이라 아무 팀에나 즉시 가입됐다. 바로 가입은 비공개 inviteCode로만
- **관리자 API 권한**: `/delete-requests`·`/{teamUid}/delete-approve`·`/delete-reject`에 `@PreAuthorize("hasRole('ROLE_ADMIN')")` — 예전엔 로그인 없이도 호출 가능
- `createTeam`: 가입 신청·결제 대기·탈퇴 신청 중이면 생성 불가(예전엔 APPROVED만 봐서 탈퇴 신청 중에 새 팀을 만들면 두 팀 소속)
- `joinTeam`·초대 링크 가입: ACTIVE 팀만
- `processJoinRequest`: 회원 행을 잠그고 다시 읽어 **PENDING만** 처리(승인 연타·재승인으로 memberCount 이중 증가, APPROVED 팀원 "거절" 방지)
- `delegateOwner`: 새 운영자는 **APPROVED 팀원**이고 다른 ACTIVE 팀을 운영하지 않아야 함, 본인 위임 불가
- `approveDeleteTeam`: PAYMENT_PENDING·LEAVE_PENDING 팀원도 REJECTED 처리 + 팀원들의 월 회비 구독 해지(예전엔 삭제된 팀 회비가 계속 청구됨)
- `cancelJoinRequest`: 결제 대기 중 취소면 첫 청구 전 구독도 해지

## 팀 상태 (TeamStatus)

- `ACTIVE` — 정상 운영 중
- `DELETE_REQUESTED` — 운영자 삭제 요청, 관리자 승인 대기
- `DELETED` — 소프트 삭제 (실제 삭제 X)

## 권한 확인 패턴

```java
// 운영자 확인: team.getOwnerUid()로 비교 (TeamMember 역할 X)
if (!team.getOwnerUid().equals(userUid)) {
    throw new IllegalArgumentException("권한이 없습니다.");
}
```

## 삭제된 팀 접근 차단

`getTeamDetail(uid)` / `getTeamByCode(teamCode)` 모두 `status == DELETED`면 "존재하지 않는 팀입니다"
예외를 던짐 — 삭제된 팀의 `teamCode`(`DEL_...`)로 직접 URL 접근(`/team/:teamCode`) 시에도 상세 정보가
노출되지 않도록 방지 (2026-08). 프론트 `teamPage.vue`는 이 예외를 받으면 홈으로 리다이렉트.

## 팀 코드

- 8자리 대문자 + 숫자 랜덤 생성 (`SecureRandom`)
- 중복 확인 후 저장 (`existsByTeamCode`)
- 팀 코드는 공개값(팀 페이지 주소) — 이걸로 바로 가입하는 `joinTeamByCode`는 막음. 바로 가입은 inviteCode로만
- `teamCode` 컬럼은 DB에 `unique=true, nullable=false` 제약이 있고 소프트 삭제라 DELETED 팀도 행이 남음 →
  삭제된 팀의 코드는 재사용 허용 정책(`existsByTeamCodeAndStatusNot(.., DELETED)`)과 실제 DB 제약이 어긋나
  같은 코드로 재가입 시 `DataIntegrityViolationException`이 발생하는 버그가 있었음.
  `approveDeleteTeam()`에서 삭제 처리 시 `teamCode`를 `"DEL_" + 랜덤값`으로 치환해 원래 코드값을 비워주는 방식으로 해결 (2026-07).

## 회원 모집 (recruitingMembers)

- `saveRecruitment()`: 모집 설정 저장 + `recruitingMembers = true`
- `stopRecruitment()`: `recruitingMembers = false`
- 모집 중 팀 목록 필터: `findRecruitingTeams()` (native query — sort 없는 Pageable 사용)
- `getTeamList`/`getTeamListBySigungu`의 `recruiting=true` 조회는 `findByStatusAndRecruitingMembersTrue*` 사용 — DELETED 팀은 `recruitingMembers`가 남아있어도 목록에서 제외됨 (status=ACTIVE 필수)

## memberCount 관리

팀원 수(`memberCount`)는 DB 집계가 아닌 Team 엔티티에 직접 저장합니다.
가입 승인/초대 코드 가입 시 `+1`, 탈퇴 시 `-1` 직접 업데이트 필요.

## 주요 서비스 메서드

| 메서드 | 설명 |
|--------|------|
| `createTeam` | BR-01, BR-02 검증 후 팀 생성 + 운영자 자동 가입 |
| `joinTeam` | PENDING 상태로 가입 신청 |
| `joinTeamByCode` | **막힘(2026-12-04)** — 공개 teamCode로 즉시 가입되던 API. 항상 예외 |
| `joinTeamByInviteCode` | 비공개 inviteCode(초대 링크)로 즉시 APPROVED 가입 — 회비 여부 무관 |
| `processJoinRequest` | 승인(APPROVED)/거절(REJECTED) 처리, 승인 시 BR-01 재검증 |
| `delegateOwner` | 운영자 위임 — 기존 OWNER → MEMBER, 새 MEMBER → OWNER |
| `deleteTeam` | 소프트 삭제 (status = DELETED) |
| `checkMembershipStatus` | 가입 가능 여부 종합 체크 (BR-01, BR-02) |
| `getMyApplicationStatus` | 신청내역 '팀' 탭용 — PENDING/PAYMENT_PENDING/APPROVED/LEAVE_PENDING/NONE 통합 현황 (`getMyPendingInfo`와 달리 REJECTED만 남은 경우도 NONE으로 처리하고, PAYMENT_PENDING이면 남은 결제 정보도 포함) |
| `kickMember` | 운영자의 팀원 강제 탈퇴(2026-10) — APPROVED/LEAVE_PENDING/PAYMENT_PENDING 대상, 운영자 본인 불가. 탈퇴 승인과 같은 `removeMember`(삭제 + memberCount -1 + 구독 해지) 후 "팀 강제 탈퇴" 알림. 팀 설정 > 회비·회원 관리 화면에서 호출 |
| `processLeaveRequest` | 탈퇴 승인 시 `TeamMember` 삭제 + `TeamFeeSubscription`(ACTIVE)도 함께 해지(2026-08, 탈퇴 후 계속 청구되던 버그 수정) |

## 미완성 기능 (TODO)

- [ ] 운영자 위임 후에도 정산 지급 계좌(이니시스 서브몰)는 이전 운영자 계좌 그대로 — 위임 시 지급 계좌 재등록을 강제할지 결정 필요
- [ ] 팀 삭제 요청(`requestDeleteTeam`)이 서버에서 진행 중 매치·게스트 모집 여부(`checkDeleteEligibility`)를 확인하지 않음 — 화면에서만 확인
- [ ] 결제 대기 중 가입 취소 시 이미 낸 가입비 환불 정책 없음

## 알림 링크(actionUrl) 규칙 (2026-12-07)
- `/team-recruit-detail/:teamUid` 화면은 **uid**로 팀을 조회한다. 팀 코드(teamCode)를 넣으면 '팀 정보를 찾을 수 없습니다'가 뜬다
  (화면이 실패 시 코드로 한 번 더 찾도록 보완은 했지만, 새 링크는 uid로 만든다).
- 가입 신청 완료(신청자에게) → `/pending-approval` (승인 대기 화면)
- 가입 승인 → `/team/{teamCode}` (팀 페이지 라우트는 teamCode 기준이라 그대로)
- 가입 거절 → `/team-recruit-detail/{teamUid}`
