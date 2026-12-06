-- =====================================================================
-- 뛰장 실서버 전체 테스트 — 테스트 데이터 정리(복구) (2026-12)
--
-- 실행:  mysql -uttwijang -p ttwijang < qa/02_cleanup.sql
--
-- ■ 지우는 대상 (이 조건에 걸리는 것만)
--   계정 : 아이디가 qa.%@ttwijang.test  (테스트 중 앱에서 새로 가입한 계정도 이 형식으로 만들 것)
--   팀   : uid가 qa000000- 로 시작 / 운영자가 테스트 계정 / 지역이 QA테스트구
--   리그 : uid가 qa000000- 로 시작 / 이름이 [QA] 로 시작 / 지역이 QA테스트구
--   관리자 화면에서 만든 공지·FAQ·배너 : 제목이 [QA] 로 시작
--   그리고 위 대상에 딸린 매치·신청·게시글·댓글·알림·캐시·정산·회비 등
--
-- ■ 남기는 것 (일부러)
--   - payment_request / payment_result / payment_result_card : 실제 카드 승인·취소 기록. 이니시스 정산 대사와
--     맞춰봐야 하므로 지우지 않는다(맨 아래 주석 참고).
--   - attached_file(업로드한 이미지 파일 기록) : 실제 파일은 서버 디스크에 남는다. 용량 문제가 없으면 무시.
--
-- ■ 먼저 해둘 것
--   - 팀 회비 정기결제를 등록했다면 앱에서 "정기결제 해지"를 먼저 하기 (여기서 구독 행도 지우지만, 해지를 거치는 게 깔끔)
--   - 정산(지급대행)은 테스트 팀에 대해 실제 송금을 실행하지 말 것
--
-- 외래키 검사를 켠 채로 자식 → 부모 순서로 지운다. 예상 못 한 실데이터가 테스트 데이터를 참조하면
-- 오류로 멈추고 ROLLBACK 된다 — 그 경우 오류 메시지를 보고 확인할 것(강제로 FK를 끄지 말 것).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 대상 목록 (일반 테이블 — MySQL 임시 테이블은 한 쿼리에서 두 번 못 읽어서)
--   uid 컬럼 타입을 직접 적지 않는다: SELECT 원본 컬럼의 콜레이션을 그대로 물려받아야 비교 시 콜레이션 충돌이 안 난다.
--   CREATE TABLE은 MySQL에서 트랜잭션을 자동 커밋하므로, 목록은 트랜잭션 시작 전에 모두 만든다.
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS _qa_users, _qa_teams, _qa_leagues, _qa_matches, _qa_lmatches, _qa_recruits, _qa_posts,
                     _qa_settlements, _qa_touched_teams, _qa_touched_leagues;

CREATE TABLE _qa_users (INDEX (uid))
  SELECT uid FROM user WHERE user_id LIKE 'qa.%@ttwijang.test' OR uid LIKE 'qa000000-%';

CREATE TABLE _qa_teams (INDEX (uid))
  SELECT uid FROM team
   WHERE uid LIKE 'qa000000-%' OR region_sigungu = 'QA테스트구'
      OR owner_uid IN (SELECT uid FROM _qa_users);

CREATE TABLE _qa_leagues (INDEX (uid))
  SELECT uid FROM league WHERE uid LIKE 'qa000000-%' OR name LIKE '[QA]%' OR region_sigungu = 'QA테스트구';

CREATE TABLE _qa_matches (INDEX (uid))
  SELECT uid FROM futsal_match
   WHERE host_team_uid IN (SELECT uid FROM _qa_teams) OR guest_team_uid IN (SELECT uid FROM _qa_teams)
      OR opponent_team_uid IN (SELECT uid FROM _qa_teams) OR uid LIKE 'qa000000-%';

CREATE TABLE _qa_lmatches (INDEX (uid))
  SELECT uid FROM league_match
   WHERE league_uid IN (SELECT uid FROM _qa_leagues)
      OR home_team_uid IN (SELECT uid FROM _qa_teams) OR away_team_uid IN (SELECT uid FROM _qa_teams);

CREATE TABLE _qa_recruits (INDEX (uid))
  SELECT uid FROM guest_recruitment
   WHERE team_uid IN (SELECT uid FROM _qa_teams) OR match_uid IN (SELECT uid FROM _qa_matches);

CREATE TABLE _qa_posts (INDEX (uid))
  SELECT uid FROM post
   WHERE uid IS NOT NULL
     AND (team_uid IN (SELECT uid FROM _qa_teams) OR user_uid IN (SELECT uid FROM _qa_users));

CREATE TABLE _qa_settlements (INDEX (uid))
  SELECT uid FROM settlement WHERE team_uid IN (SELECT uid FROM _qa_teams);

-- 테스트 계정이 실제 팀에 가입했거나 테스트 팀이 실제 리그에 참가했던 경우 — 지운 뒤 인원·팀 수를 다시 맞출 대상
CREATE TABLE _qa_touched_teams (INDEX (uid))
  SELECT DISTINCT team_uid AS uid FROM team_member
   WHERE user_uid IN (SELECT uid FROM _qa_users) AND team_uid NOT IN (SELECT uid FROM _qa_teams);

CREATE TABLE _qa_touched_leagues (INDEX (uid))
  SELECT DISTINCT league_uid AS uid FROM league_team
   WHERE team_uid IN (SELECT uid FROM _qa_teams) AND league_uid NOT IN (SELECT uid FROM _qa_leagues);

-- 지우기 전 대상 수 (확인용)
SELECT 'users' k, COUNT(*) v FROM _qa_users
UNION ALL SELECT 'teams', COUNT(*) FROM _qa_teams
UNION ALL SELECT 'leagues', COUNT(*) FROM _qa_leagues
UNION ALL SELECT 'matches', COUNT(*) FROM _qa_matches
UNION ALL SELECT 'league_matches', COUNT(*) FROM _qa_lmatches
UNION ALL SELECT 'guest_recruitments', COUNT(*) FROM _qa_recruits
UNION ALL SELECT 'posts', COUNT(*) FROM _qa_posts
UNION ALL SELECT 'settlements', COUNT(*) FROM _qa_settlements
UNION ALL SELECT 'real_teams_touched', COUNT(*) FROM _qa_touched_teams
UNION ALL SELECT 'real_leagues_touched', COUNT(*) FROM _qa_touched_leagues;

-- 여기부터 하나의 트랜잭션 — 중간에 오류가 나면 mysql 클라이언트가 멈추고 접속이 끊기면서 전부 롤백된다
START TRANSACTION;

-- ---------------------------------------------------------------------
-- 게스트 모집 / 매치
-- ---------------------------------------------------------------------
DELETE FROM guest_application
 WHERE recruitment_uid IN (SELECT uid FROM _qa_recruits) OR user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM guest_recruitment WHERE uid IN (SELECT uid FROM _qa_recruits);

DELETE FROM manner_rating
 WHERE match_uid IN (SELECT uid FROM _qa_matches) OR match_uid IN (SELECT uid FROM _qa_lmatches)
    OR rater_uid IN (SELECT uid FROM _qa_users)
    OR target_uid IN (SELECT uid FROM _qa_users) OR target_uid IN (SELECT uid FROM _qa_teams);

DELETE FROM match_application
 WHERE match_uid IN (SELECT uid FROM _qa_matches)
    OR applicant_team_uid IN (SELECT uid FROM _qa_teams) OR applicant_user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM futsal_match WHERE uid IN (SELECT uid FROM _qa_matches);

-- ---------------------------------------------------------------------
-- 리그
-- ---------------------------------------------------------------------
DELETE FROM league_match_application
 WHERE league_match_uid IN (SELECT uid FROM _qa_lmatches)
    OR team_uid IN (SELECT uid FROM _qa_teams) OR user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM league_match_score_submission
 WHERE match_uid IN (SELECT uid FROM _qa_lmatches) OR team_uid IN (SELECT uid FROM _qa_teams);
DELETE FROM league_match WHERE uid IN (SELECT uid FROM _qa_lmatches);
DELETE FROM league_team
 WHERE league_uid IN (SELECT uid FROM _qa_leagues) OR team_uid IN (SELECT uid FROM _qa_teams);
DELETE FROM banner WHERE league_uid IN (SELECT uid FROM _qa_leagues) OR team_uid IN (SELECT uid FROM _qa_teams);
DELETE FROM league WHERE uid IN (SELECT uid FROM _qa_leagues);

-- 테스트 팀이 실제 리그에 참가했었다면 그 리그의 참가 팀 수를 다시 맞춘다
UPDATE league l
   SET current_teams = (SELECT COUNT(*) FROM league_team lt WHERE lt.league_uid = l.uid AND lt.withdrawn = 0)
 WHERE l.uid IN (SELECT uid FROM _qa_touched_leagues);

-- ---------------------------------------------------------------------
-- 팀 부가 데이터 (모집·광고·회비·정산·지급 계좌)
-- ---------------------------------------------------------------------
DELETE FROM member_recruitment WHERE team_uid IN (SELECT uid FROM _qa_teams);
DELETE FROM team_sponsorship
 WHERE team_uid IN (SELECT uid FROM _qa_teams) OR sponsor_user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM team_sponsor_banner WHERE team_uid IN (SELECT uid FROM _qa_teams);
DELETE FROM team_fee_payment
 WHERE team_uid IN (SELECT uid FROM _qa_teams) OR user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM team_fee_subscription
 WHERE team_uid IN (SELECT uid FROM _qa_teams) OR user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM settlement_item WHERE settlement_uid IN (SELECT uid FROM _qa_settlements);
DELETE FROM settlement WHERE uid IN (SELECT uid FROM _qa_settlements);
DELETE FROM team_payout_account WHERE team_uid IN (SELECT uid FROM _qa_teams);
DELETE FROM point_history
 WHERE team_uid IN (SELECT uid FROM _qa_teams) OR user_uid IN (SELECT uid FROM _qa_users);

-- ---------------------------------------------------------------------
-- 게시글·댓글 (답글 → 원댓글 순서, 댓글은 테스트 계정이 실제 팀 글에 단 것도 포함)
-- ---------------------------------------------------------------------
DELETE FROM comment WHERE parent_uid IS NOT NULL
   AND (post_uid IN (SELECT uid FROM _qa_posts) OR user_uid IN (SELECT uid FROM _qa_users));
DELETE FROM comment
 WHERE post_uid IN (SELECT uid FROM _qa_posts) OR user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM post_like
 WHERE post_uid IN (SELECT uid FROM _qa_posts) OR user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM post_tag      WHERE post_uid IN (SELECT uid FROM _qa_posts);
DELETE FROM post_file     WHERE post_uid IN (SELECT uid FROM _qa_posts);
DELETE FROM post_data     WHERE post_uid IN (SELECT uid FROM _qa_posts);
DELETE FROM post_category WHERE post_uid IN (SELECT uid FROM _qa_posts);
DELETE FROM post          WHERE uid IN (SELECT uid FROM _qa_posts);

-- ---------------------------------------------------------------------
-- 신고·차단
-- ---------------------------------------------------------------------
DELETE FROM content_report
 WHERE reporter_uid IN (SELECT uid FROM _qa_users) OR target_user_uid IN (SELECT uid FROM _qa_users)
    OR target_uid IN (SELECT uid FROM _qa_teams) OR target_uid IN (SELECT uid FROM _qa_posts)
    OR target_uid IN (SELECT uid FROM _qa_users);
DELETE FROM user_block
 WHERE blocker_uid IN (SELECT uid FROM _qa_users) OR blocked_uid IN (SELECT uid FROM _qa_users);

-- ---------------------------------------------------------------------
-- 팀원 → 팀
--   테스트 계정이 실제 팀에 가입했었다면 그 팀의 인원 수를 다시 맞춘다
-- ---------------------------------------------------------------------
DELETE FROM team_member
 WHERE team_uid IN (SELECT uid FROM _qa_teams) OR user_uid IN (SELECT uid FROM _qa_users);

UPDATE team t
   SET member_count = (SELECT COUNT(*) FROM team_member m WHERE m.team_uid = t.uid AND m.status = 'APPROVED')
 WHERE t.uid IN (SELECT uid FROM _qa_touched_teams);

DELETE FROM team WHERE uid IN (SELECT uid FROM _qa_teams);

-- ---------------------------------------------------------------------
-- 계정 부가 데이터 → 계정
-- ---------------------------------------------------------------------
DELETE FROM notification     WHERE user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM cash_transaction WHERE user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM cash_wallet      WHERE user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM user_fcm_token   WHERE user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM withdraw_history WHERE user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM review_like      WHERE user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM user_role        WHERE user_uid IN (SELECT uid FROM _qa_users);
DELETE FROM user             WHERE uid IN (SELECT uid FROM _qa_users);

-- ---------------------------------------------------------------------
-- 관리자 화면에서 만든 테스트 콘텐츠 + 테스트 지역
-- ---------------------------------------------------------------------
DELETE FROM notice WHERE title LIKE '[QA]%';
DELETE FROM faq    WHERE question LIKE '[QA]%';
DELETE FROM banner WHERE title LIKE '[QA]%';
DELETE FROM region_code WHERE code = '4899' AND name = 'QA테스트구';
-- 자동 점검 스크립트가 올린 이미지(파일명 qa-e2e-*) 기록. 디스크의 실제 파일은 아래 조회로 경로를 얻어 서버에서 지운다:
--   SELECT file_path, file_name FROM attached_file WHERE original_name LIKE 'qa-e2e-%';
DELETE FROM attached_file WHERE original_name LIKE 'qa-e2e-%';

COMMIT;

DROP TABLE IF EXISTS _qa_users, _qa_teams, _qa_leagues, _qa_matches, _qa_lmatches, _qa_recruits, _qa_posts,
                     _qa_settlements, _qa_touched_teams, _qa_touched_leagues;

-- ---------------------------------------------------------------------
-- 정리 후 확인 — 모두 0이어야 한다
-- ---------------------------------------------------------------------
SELECT 'users' k, COUNT(*) v FROM user WHERE user_id LIKE 'qa.%@ttwijang.test' OR uid LIKE 'qa000000-%'
UNION ALL SELECT 'teams', COUNT(*) FROM team WHERE uid LIKE 'qa000000-%' OR region_sigungu = 'QA테스트구'
UNION ALL SELECT 'leagues', COUNT(*) FROM league WHERE name LIKE '[QA]%' OR region_sigungu = 'QA테스트구'
UNION ALL SELECT 'region', COUNT(*) FROM region_code WHERE name = 'QA테스트구'
UNION ALL SELECT 'notice/faq/banner', (SELECT COUNT(*) FROM notice WHERE title LIKE '[QA]%')
                                    + (SELECT COUNT(*) FROM faq WHERE question LIKE '[QA]%')
                                    + (SELECT COUNT(*) FROM banner WHERE title LIKE '[QA]%');

-- ---------------------------------------------------------------------
-- (참고) 남겨둔 카드 결제 기록 확인 — 이니시스 관리자 화면의 승인·취소 내역과 맞는지 볼 때
--   SELECT * FROM payment_request WHERE user_uid LIKE 'qa000000-%' ORDER BY created_date;
--   테스트 중 새로 가입한 계정(qa.new…)의 결제는 user_uid가 qa000000-이 아니므로, 정리 전에 uid를 적어두거나
--   정리 전에 아래로 확인:
--   SELECT p.* FROM payment_request p JOIN user u ON u.uid = p.user_uid WHERE u.user_id LIKE 'qa.%@ttwijang.test';
-- ---------------------------------------------------------------------
