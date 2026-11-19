-- 정산 시나리오 테스트 데이터 — **로컬 개발 DB에서만** 실행할 것 (운영 DB 금지)
-- 날짜는 오늘 기준 상대값이라 언제 실행해도 같은 결과가 나온다. 모든 행 uid는 'vt-'로 시작 → cleanup.sql로 삭제.
--
-- 대상 팀: 아래 @team을 테스트할 팀 uid로 바꿔도 된다(기본: 운영자가 있는 첫 팀)
SET @team = (SELECT uid FROM team WHERE owner_uid IS NOT NULL ORDER BY uid LIMIT 1);
SET @w1 = (SELECT uid FROM cash_wallet ORDER BY uid LIMIT 1);
SET @u1 = (SELECT user_uid FROM cash_wallet WHERE uid = @w1);
SET @w2 = (SELECT uid FROM cash_wallet ORDER BY uid LIMIT 1 OFFSET 1);
SET @u2 = (SELECT user_uid FROM cash_wallet WHERE uid = @w2);
SET @L  = DATE_FORMAT(CURDATE() - INTERVAL 1 MONTH, '%Y-%m-01');   -- 지난달 1일 (정산 대상 월)
SET @L2 = DATE_FORMAT(CURDATE() - INTERVAL 2 MONTH, '%Y-%m-01');   -- 지지난달 1일

INSERT INTO futsal_match (uid, host_team_uid, match_date, match_time, status, fee, stadium_name) VALUES
  ('vt-m1', @team, @L + INTERVAL 4 DAY,  '10:00', 'COMPLETED',  10000, '[테스트] 지지난달 결제·지난달 경기'),
  ('vt-m2', @team, @L + INTERVAL 9 DAY,  '10:00', 'COMPLETED',  10000, '[테스트] 지난달 경기'),
  ('vt-m3', @team, @L + INTERVAL 19 DAY, '10:00', 'RECRUITING', 10000, '[테스트] 미완료 경기');

INSERT INTO cash_transaction (uid, wallet_uid, user_uid, type, amount, reference_uid, reference_type, created_date, status) VALUES
  -- 지지난달에 결제하고 지난달에 경기 → 지난달 정산에 잡혀야 함 (예전엔 어디에도 안 잡히던 건)
  ('vt-c1', @w1, @u1, 'USE',    10000, 'vt-m1', 'MATCH', @L2 + INTERVAL 24 DAY, 'COMPLETED'),
  ('vt-c2', @w2, @u2, 'USE',    10000, 'vt-m1', 'MATCH', @L2 + INTERVAL 25 DAY, 'COMPLETED'),
  -- 위 c2를 신청 취소로 환불 → 정산에서 -10000 상계
  ('vt-c3', @w2, @u2, 'REFUND', 10000, 'vt-m1', 'MATCH', @L2 + INTERVAL 26 DAY, 'COMPLETED'),
  ('vt-c4', @w1, @u1, 'USE',    10000, 'vt-m2', 'MATCH', @L, 'COMPLETED'),
  -- 가입비
  ('vt-c5', @w1, @u1, 'USE',     5000, @team, 'TEAM_JOIN_FEE', @L + INTERVAL 14 DAY, 'COMPLETED'),
  -- 정산되면 안 되는 것들: 미완료 매치 / 리그·게스트(본사 수익) — reference_uid에 팀 uid를 넣어도 새면 안 됨
  ('vt-c6', @w1, @u1, 'USE',     7777, 'vt-m3', 'MATCH',  @L + INTERVAL 1 DAY, 'COMPLETED'),
  ('vt-c7', @w1, @u1, 'USE',    99999, @team,   'LEAGUE', @L + INTERVAL 2 DAY, 'COMPLETED'),
  ('vt-c8', @w1, @u1, 'USE',    88888, @team,   'GUEST',  @L + INTERVAL 2 DAY, 'COMPLETED');

-- 기대값: 지난달 정산 = 10000 + 10000 - 10000 + 10000 + 5000 = 25,000원 (결제 4건, 매치 20,000 / 가입비 5,000)
--         지지난달 = 이 팀 행 없음 (c1·c2는 경기일 기준이라 지난달로 귀속)
SELECT @team AS team_uid, (SELECT name FROM team WHERE uid = @team) AS team_name,
       DATE_FORMAT(@L, '%Y-%m') AS settle_period, 25000 AS expected_amount;
