-- seed.sql로 넣은 테스트 데이터와, 테스트 중 만든 정산서·알림·캐시 기록을 지운다. **로컬 개발 DB에서만.**
-- 테스트 데이터(vt-*)를 담은 정산서만 지우므로 다른 정산서는 건드리지 않는다.
CREATE TEMPORARY TABLE vt_settlements AS
  SELECT DISTINCT settlement_uid AS uid FROM settlement_item WHERE source_uid LIKE 'vt-%';

DELETE FROM notification     WHERE reference_type = 'SETTLEMENT' AND reference_uid IN (SELECT uid FROM vt_settlements);
DELETE FROM cash_transaction WHERE type = 'SETTLEMENT' AND reference_uid IN (SELECT uid FROM vt_settlements);
DELETE FROM settlement_item  WHERE settlement_uid IN (SELECT uid FROM vt_settlements);
DELETE FROM settlement       WHERE uid IN (SELECT uid FROM vt_settlements);
DROP TEMPORARY TABLE vt_settlements;

DELETE FROM cash_transaction WHERE uid LIKE 'vt-%';
DELETE FROM futsal_match     WHERE uid LIKE 'vt-%';

-- 테스트로 등록한 지급 계좌(서브몰)도 지우려면 팀 uid를 넣어 실행:
-- DELETE FROM team_payout_account WHERE team_uid = '<팀 uid>';
