-- =====================================================================
-- 뛰장 실서버 전체 테스트 — 테스트 데이터 생성 (2026-12)
--
-- 실행:  mysql -uttwijang -p ttwijang < qa/01_seed.sql
-- 되돌리기: qa/02_cleanup.sql
--
-- ■ 격리 방법
--   - 테스트 팀·리그는 전용 지역 "경상남도 > QA테스트구"에만 만든다.
--     매치·리그 목록은 팀 지역으로 걸러지므로, 실사용자(진주시)에게는 보이지 않는다.
--     (지역 선택 목록에 "QA테스트구"가 하나 더 보이는 것만 예외 — 정리 시 삭제)
--   - 테스트 계정은 모두 아이디가 qa.*@ttwijang.test 형식이다. 정리 스크립트는 이 형식과
--     uid 접두어 qa000000- 으로만 대상을 찾는다.
--
-- ■ 계정 (비밀번호 공통: Qatest1234!) — 앱/관리자 "이메일 로그인"
--   qa.admin@ttwijang.test    관리자 (관리자 페이지 전용)
--   qa.owner1@ttwijang.test   QA테스트A 운영자   캐시 50,000
--   qa.member1@ttwijang.test  QA테스트A 회원     캐시 30,000
--   qa.owner2@ttwijang.test   QA테스트B 운영자   캐시 50,000
--   qa.member2@ttwijang.test  QA테스트B 회원     캐시 30,000
--   qa.free@ttwijang.test     팀 없음(가입 신청·게스트·팀 생성용)  캐시 30,000
--   qa.leave@ttwijang.test    팀 없음(회원 탈퇴 테스트용)  캐시 5,000
--
--   캐시는 "관리자 지급(EARN)"과 같은 형태로 넣는다(지갑 잔액 = 충전 건 잔여 합계 불변식 유지, 1년 뒤 소멸).
--
-- ■ 미리 만들어 두는 경기 (화면에서 과거 날짜 경기는 만들 수 없어서)
--   - 친선 매치(어제 19:00, A 홈 vs B 원정, MATCHED) → 경기 종료·점수 입력·매너 평가
--   - [QA] 테스트 리그(진행 중, A·B 참가)
--       · 어제 경기(SCHEDULED)  → 양 팀 점수 제출·자동 확정·순위표
--       · 7일 뒤 경기(SCHEDULED) → 팀원 리그 경기 참가 신청·취소
--   - [QA] 참가 신청 리그(모집 중, 참가비 1,000) → 운영자 리그 참가(캐시 차감)
--
-- 여러 번 실행하면 키 중복으로 실패한다 — 다시 넣으려면 02_cleanup.sql 먼저.
-- =====================================================================

START TRANSACTION;

SET @site := '00070154-eb1d-4972-97b0-03365762fcc1';
SET @pw   := '$2a$10$mktSBLeAImpEr.peJl8rS.AvSe6SUeILVW0N0gDtghMh8B/rXaeHC'; -- Qatest1234!
SET @sido := '경상남도';
SET @sgg  := 'QA테스트구';

-- ---------------------------------------------------------------------
-- 0) 테스트 전용 지역
-- ---------------------------------------------------------------------
INSERT INTO region_code (uid, code, name, parent_code, level, sort_order, enabled)
VALUES ('qa000000-0000-0000-0000-00000000r001', '4899', @sgg, '48', 2, 999, 1);

-- ---------------------------------------------------------------------
-- 1) 계정
-- ---------------------------------------------------------------------
INSERT INTO user (uid, site_uid, user_id, user_password, actual_name, concat_number, enabled, not_locked,
                  birth, email, gender, withdraw_status, join_status, marketing_status, point,
                  register_info_status, create_date)
VALUES
 ('qa000000-0000-0000-0000-00000000u001', @site, 'qa.admin@ttwijang.test',   @pw, 'QA관리자', '01000000001', 1, 1, '1990-01-01', 'qa.admin@ttwijang.test',   0, 0, 1, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-00000000u002', @site, 'qa.owner1@ttwijang.test',  @pw, 'QA운영자A', '01000000002', 1, 1, '1990-01-01', 'qa.owner1@ttwijang.test',  0, 0, 1, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-00000000u003', @site, 'qa.member1@ttwijang.test', @pw, 'QA회원A',   '01000000003', 1, 1, '1995-05-05', 'qa.member1@ttwijang.test', 0, 0, 1, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-00000000u004', @site, 'qa.owner2@ttwijang.test',  @pw, 'QA운영자B', '01000000004', 1, 1, '1988-03-03', 'qa.owner2@ttwijang.test',  0, 0, 1, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-00000000u005', @site, 'qa.member2@ttwijang.test', @pw, 'QA회원B',   '01000000005', 1, 1, '1997-07-07', 'qa.member2@ttwijang.test', 1, 0, 1, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-00000000u006', @site, 'qa.free@ttwijang.test',    @pw, 'QA무소속',  '01000000006', 1, 1, '2000-10-10', 'qa.free@ttwijang.test',    0, 0, 1, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-00000000u007', @site, 'qa.leave@ttwijang.test',   @pw, 'QA탈퇴용',  '01000000007', 1, 1, '1992-02-02', 'qa.leave@ttwijang.test',   0, 0, 1, 0, 0, 0, NOW());

INSERT INTO user_role (uid, user_uid, role_code, created_date) VALUES
 ('qa000000-0000-0000-0000-0000000ur001', 'qa000000-0000-0000-0000-00000000u001', 'ROLE_ADMIN', NOW()),
 ('qa000000-0000-0000-0000-0000000ur002', 'qa000000-0000-0000-0000-00000000u002', 'ROLE_USER',  NOW()),
 ('qa000000-0000-0000-0000-0000000ur003', 'qa000000-0000-0000-0000-00000000u003', 'ROLE_USER',  NOW()),
 ('qa000000-0000-0000-0000-0000000ur004', 'qa000000-0000-0000-0000-00000000u004', 'ROLE_USER',  NOW()),
 ('qa000000-0000-0000-0000-0000000ur005', 'qa000000-0000-0000-0000-00000000u005', 'ROLE_USER',  NOW()),
 ('qa000000-0000-0000-0000-0000000ur006', 'qa000000-0000-0000-0000-00000000u006', 'ROLE_USER',  NOW()),
 ('qa000000-0000-0000-0000-0000000ur007', 'qa000000-0000-0000-0000-00000000u007', 'ROLE_USER',  NOW());

-- ---------------------------------------------------------------------
-- 2) 캐시 — 지갑 + 지급 건(lot). balance = remaining_amount 합계
-- ---------------------------------------------------------------------
INSERT INTO cash_wallet (uid, user_uid, balance, total_charged, total_used, total_refunded, created_date) VALUES
 ('qa000000-0000-0000-0000-0000000w0002', 'qa000000-0000-0000-0000-00000000u002', 50000, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-0000000w0003', 'qa000000-0000-0000-0000-00000000u003', 30000, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-0000000w0004', 'qa000000-0000-0000-0000-00000000u004', 50000, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-0000000w0005', 'qa000000-0000-0000-0000-00000000u005', 30000, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-0000000w0006', 'qa000000-0000-0000-0000-00000000u006', 30000, 0, 0, 0, NOW()),
 ('qa000000-0000-0000-0000-0000000w0007', 'qa000000-0000-0000-0000-00000000u007',  5000, 0, 0, 0, NOW());

INSERT INTO cash_transaction (uid, type, wallet_uid, user_uid, amount, balance_after, description, reference_type,
                              status, remaining_amount, expire_date, expire_notice_sent, created_date)
SELECT CONCAT('qa000000-0000-0000-0000-0000000t', RIGHT(w.uid, 4)), 'EARN', w.uid, w.user_uid, w.balance, w.balance,
       'QA 테스트 지급', 'ADMIN', 'COMPLETED', w.balance, DATE_ADD(NOW(), INTERVAL 1 YEAR), 0, NOW()
FROM cash_wallet w WHERE w.uid LIKE 'qa000000-%';

-- ---------------------------------------------------------------------
-- 3) 팀 — A(가입비 없음) / B(가입비 3,000 — 캐시 차감 확인용)
-- ---------------------------------------------------------------------
INSERT INTO team (uid, name, team_code, invite_code, description, established_year, region_sido, region_sigungu,
                  home_stadium, age_groups, gender_type, skill_level, manner_score, member_count, total_sponsorship,
                  owner_uid, status, monthly_fee, join_fee, recruiting_members, created_date)
VALUES
 ('qa000000-0000-0000-0000-00000000t0a1', 'QA테스트A', 'qa-team-a', 'qa000000invite0000000000000000a1',
  '[QA] 테스트 팀 A — 실사용 팀 아님', 2026, @sido, @sgg, 'QA 테스트 구장', 0, 0, 1, 4.0, 2, 0,
  'qa000000-0000-0000-0000-00000000u002', 'ACTIVE', 0, 0, 1, NOW()),
 ('qa000000-0000-0000-0000-00000000t0b1', 'QA테스트B', 'qa-team-b', 'qa000000invite0000000000000000b1',
  '[QA] 테스트 팀 B — 실사용 팀 아님', 2026, @sido, @sgg, 'QA 테스트 구장', 0, 2, 1, 4.0, 2, 0,
  'qa000000-0000-0000-0000-00000000u004', 'ACTIVE', 0, 3000, 1, NOW());

INSERT INTO team_member (uid, team_uid, user_uid, role, position, back_number, status, joined_date, fee_overdue, created_date) VALUES
 ('qa000000-0000-0000-0000-0000000m0a01', 'qa000000-0000-0000-0000-00000000t0a1', 'qa000000-0000-0000-0000-00000000u002', 'OWNER',  NULL, 10, 'APPROVED', NOW(), 0, NOW()),
 ('qa000000-0000-0000-0000-0000000m0a02', 'qa000000-0000-0000-0000-00000000t0a1', 'qa000000-0000-0000-0000-00000000u003', 'MEMBER', NULL,   7, 'APPROVED', NOW(), 0, NOW()),
 ('qa000000-0000-0000-0000-0000000m0b01', 'qa000000-0000-0000-0000-00000000t0b1', 'qa000000-0000-0000-0000-00000000u004', 'OWNER',  NULL,  4, 'APPROVED', NOW(), 0, NOW()),
 ('qa000000-0000-0000-0000-0000000m0b02', 'qa000000-0000-0000-0000-00000000t0b1', 'qa000000-0000-0000-0000-00000000u005', 'MEMBER', NULL, 1, 'APPROVED', NOW(), 0, NOW());

-- ---------------------------------------------------------------------
-- 4) 친선 매치 — 어제 경기(점수 입력·매너 평가용)
-- ---------------------------------------------------------------------
INSERT INTO futsal_match (uid, host_team_uid, guest_team_uid, match_type, match_date, match_time, duration_hours,
                          stadium_name, stadium_address, region_sido, region_sigungu, fee, description,
                          gender_type, status, score_reminder_sent, created_date)
VALUES ('qa000000-0000-0000-0000-00000000f001', 'qa000000-0000-0000-0000-00000000t0a1', 'qa000000-0000-0000-0000-00000000t0b1',
        'FRIENDLY', CURDATE() - INTERVAL 1 DAY, '19:00:00', 2, 'QA 테스트 구장', '경상남도 QA테스트구', @sido, @sgg, 0,
        '[QA] 어제 경기 — 점수 입력·매너 평가 테스트용', 2, 'MATCHED', 1, NOW());

INSERT INTO match_application (uid, match_uid, applicant_team_uid, applicant_user_uid, message, status, processed_date, created_date)
VALUES ('qa000000-0000-0000-0000-0000000a0f01', 'qa000000-0000-0000-0000-00000000f001', 'qa000000-0000-0000-0000-00000000t0b1',
        'qa000000-0000-0000-0000-00000000u004', 'QA 매칭 신청', 'APPROVED', NOW(), NOW());

-- ---------------------------------------------------------------------
-- 5) 리그
-- ---------------------------------------------------------------------
INSERT INTO league (uid, name, season, region_sido, region_sigungu, status, max_teams, current_teams, start_date, end_date,
                    description, rules, entry_fee, participation_points, created_date)
VALUES
 ('qa000000-0000-0000-0000-00000000l001', '[QA] 테스트 리그', '2026-QA', @sido, @sgg, 'IN_PROGRESS', 4, 2,
  CURDATE() - INTERVAL 7 DAY, CURDATE() + INTERVAL 30 DAY, '[QA] 실사용 리그 아님',
  '1. 전후반 20분\n2. 승 3점 / 무 1점 / 패 0점\n3. <규칙 표기 확인용 꺾쇠>', 0, 0, NOW()),
 ('qa000000-0000-0000-0000-00000000l002', '[QA] 참가 신청 리그', '2026-QA', @sido, @sgg, 'RECRUITING', 4, 0,
  CURDATE() + INTERVAL 14 DAY, CURDATE() + INTERVAL 45 DAY, '[QA] 참가비 1,000 캐시 차감 확인용',
  '테스트 리그', 0, 1000, NOW());

INSERT INTO league_team (uid, league_uid, team_uid, points, matches_played, wins, draws, losses, goals_for, goals_against,
                         goal_difference, status, manner_score, played, ranking, withdrawn, joined_date, created_date)
VALUES
 ('qa000000-0000-0000-0000-0000000lt001', 'qa000000-0000-0000-0000-00000000l001', 'qa000000-0000-0000-0000-00000000t0a1', 0,0,0,0,0,0,0,0, 'ACTIVE', 0, 0, 0, 0, NOW(), NOW()),
 ('qa000000-0000-0000-0000-0000000lt002', 'qa000000-0000-0000-0000-00000000l001', 'qa000000-0000-0000-0000-00000000t0b1', 0,0,0,0,0,0,0,0, 'ACTIVE', 0, 0, 0, 0, NOW(), NOW());

INSERT INTO league_match (uid, league_uid, home_team_uid, away_team_uid, round, match_date, match_time, duration_minutes,
                          stadium_name, stadium_address, status, score_reminder_sent, created_date)
VALUES
 ('qa000000-0000-0000-0000-0000000lm001', 'qa000000-0000-0000-0000-00000000l001', 'qa000000-0000-0000-0000-00000000t0a1',
  'qa000000-0000-0000-0000-00000000t0b1', 1, CURDATE() - INTERVAL 1 DAY, '20:00:00', 60, 'QA 테스트 구장', '경상남도 QA테스트구', 'SCHEDULED', 1, NOW()),
 ('qa000000-0000-0000-0000-0000000lm002', 'qa000000-0000-0000-0000-00000000l001', 'qa000000-0000-0000-0000-00000000t0b1',
  'qa000000-0000-0000-0000-00000000t0a1', 2, CURDATE() + INTERVAL 7 DAY, '20:00:00', 60, 'QA 테스트 구장', '경상남도 QA테스트구', 'SCHEDULED', 0, NOW());

-- 어제 리그 경기에 양 팀 운영자가 참가 신청(승인)해 둔 상태 — 점수 확정 후 리그 매너 평가를 해볼 수 있게
INSERT INTO league_match_application (uid, league_match_uid, team_uid, user_uid, status, created_date, processed_date)
VALUES
 ('qa000000-0000-0000-0000-000000lma001', 'qa000000-0000-0000-0000-0000000lm001', 'qa000000-0000-0000-0000-00000000t0a1',
  'qa000000-0000-0000-0000-00000000u002', 'APPROVED', NOW() - INTERVAL 3 DAY, NOW() - INTERVAL 3 DAY),
 ('qa000000-0000-0000-0000-000000lma002', 'qa000000-0000-0000-0000-0000000lm001', 'qa000000-0000-0000-0000-00000000t0b1',
  'qa000000-0000-0000-0000-00000000u004', 'APPROVED', NOW() - INTERVAL 3 DAY, NOW() - INTERVAL 3 DAY);

COMMIT;

-- 확인
SELECT 'users' k, COUNT(*) v FROM user WHERE user_id LIKE 'qa.%@ttwijang.test'
UNION ALL SELECT 'teams', COUNT(*) FROM team WHERE uid LIKE 'qa000000-%'
UNION ALL SELECT 'wallet_balance_sum', SUM(balance) FROM cash_wallet WHERE uid LIKE 'qa000000-%'
UNION ALL SELECT 'lot_remaining_sum', SUM(remaining_amount) FROM cash_transaction WHERE uid LIKE 'qa000000-%'
UNION ALL SELECT 'leagues', COUNT(*) FROM league WHERE uid LIKE 'qa000000-%';
