package com.ttwijang.cms.api.settlement.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ttwijang.cms.entity.Settlement;

public interface SettlementRepository extends JpaRepository<Settlement, String> {

    Optional<Settlement> findByTeamUidAndPeriod(String teamUid, String period);

    Page<Settlement> findAllByOrderByCreatedDateDesc(Pageable pageable);

    /**
     * 월별 팀별 정산 집계 — 매치 참가비(경기 완료 후 N일 경과한 건) + 월 회비 정기결제(PAID) 합산
     */
    @Query(nativeQuery = true, value =
        "SELECT combined.teamUid AS teamUid, t.name AS teamName, " +
        "  t.owner_uid AS ownerUid, t.refund_bank_name AS bankName, t.refund_bank_account AS bankAccount, " +
        "  SUM(combined.amount) AS totalAmount, COUNT(*) AS itemCount " +
        "FROM (" +
        "  SELECT fm.host_team_uid AS teamUid, ct.amount AS amount, ct.created_date AS createdDate " +
        "  FROM cash_transaction ct " +
        "  JOIN futsal_match fm ON ct.reference_uid = fm.uid " +
        "  WHERE ct.type = 'USE' AND ct.reference_type = 'MATCH' " +
        "    AND fm.status = 'COMPLETED' " +
        "    AND fm.match_date <= DATE_SUB(CURDATE(), INTERVAL :days DAY) " +
        "  UNION ALL " +
        "  SELECT tfp.team_uid AS teamUid, tfp.amount AS amount, tfp.paid_date AS createdDate " +
        "  FROM team_fee_payment tfp " +
        "  WHERE tfp.status = 'PAID'" +
        ") combined " +
        "JOIN team t ON combined.teamUid = t.uid " +
        "WHERE DATE_FORMAT(combined.createdDate, '%Y-%m') = :period " +
        "GROUP BY combined.teamUid, t.name, t.owner_uid, t.refund_bank_name, t.refund_bank_account")
    List<Object[]> getMonthlyRawSummary(@Param("period") String period, @Param("days") int days);

    /**
     * 월별 특정 팀 건별 내역 (모달용) — 매치 참가비 + 월 회비 정기결제 합산, N일 경과 필터 포함
     */
    @Query(nativeQuery = true, value =
        "SELECT t.name AS teamName, fm.stadium_name AS stadiumName, " +
        "  DATE_FORMAT(fm.match_date, '%Y-%m-%d') AS matchDate, " +
        "  u.actual_name AS userName, " +
        "  ct.amount AS amount, ct.created_date AS createdDate " +
        "FROM cash_transaction ct " +
        "JOIN futsal_match fm ON ct.reference_uid = fm.uid " +
        "JOIN team t ON fm.host_team_uid = t.uid " +
        "LEFT JOIN user u ON ct.user_uid = u.uid " +
        "WHERE ct.type = 'USE' AND ct.reference_type = 'MATCH' " +
        "  AND fm.host_team_uid = :teamUid " +
        "  AND fm.status = 'COMPLETED' " +
        "  AND fm.match_date <= DATE_SUB(CURDATE(), INTERVAL :days DAY) " +
        "  AND DATE_FORMAT(ct.created_date, '%Y-%m') = :period " +
        "UNION ALL " +
        "SELECT t.name AS teamName, '월 회비' AS stadiumName, " +
        "  DATE_FORMAT(tfp.paid_date, '%Y-%m-%d') AS matchDate, " +
        "  u.actual_name AS userName, " +
        "  tfp.amount AS amount, tfp.paid_date AS createdDate " +
        "FROM team_fee_payment tfp " +
        "JOIN team t ON tfp.team_uid = t.uid " +
        "LEFT JOIN user u ON tfp.user_uid = u.uid " +
        "WHERE tfp.status = 'PAID' " +
        "  AND tfp.team_uid = :teamUid " +
        "  AND DATE_FORMAT(tfp.paid_date, '%Y-%m') = :period " +
        "ORDER BY createdDate DESC")
    List<Object[]> getModalItemsRaw(
        @Param("teamUid") String teamUid,
        @Param("period") String period,
        @Param("days") int days);

    /**
     * 건별 내역 조회 (탭용, 날짜 범위 + 선택적 팀명 필터) — 매치 참가비 + 월 회비 정기결제 합산
     */
    @Query(nativeQuery = true, value =
        "SELECT teamName, stadiumName, matchDate, userName, amount, createdDate FROM (" +
        "  SELECT t.name AS teamName, fm.stadium_name AS stadiumName, " +
        "    DATE_FORMAT(fm.match_date, '%Y-%m-%d') AS matchDate, " +
        "    u.actual_name AS userName, ct.amount AS amount, ct.created_date AS createdDate " +
        "  FROM cash_transaction ct " +
        "  JOIN futsal_match fm ON ct.reference_uid = fm.uid " +
        "  JOIN team t ON fm.host_team_uid = t.uid " +
        "  LEFT JOIN user u ON ct.user_uid = u.uid " +
        "  WHERE ct.type = 'USE' AND ct.reference_type = 'MATCH' " +
        "    AND fm.status = 'COMPLETED' " +
        "    AND fm.match_date <= DATE_SUB(CURDATE(), INTERVAL :days DAY) " +
        "    AND (:teamName IS NULL OR t.name LIKE CONCAT('%', :teamName, '%')) " +
        "    AND ct.created_date BETWEEN :startDate AND :endDate " +
        "  UNION ALL " +
        "  SELECT t.name AS teamName, '월 회비' AS stadiumName, " +
        "    DATE_FORMAT(tfp.paid_date, '%Y-%m-%d') AS matchDate, " +
        "    u.actual_name AS userName, tfp.amount AS amount, tfp.paid_date AS createdDate " +
        "  FROM team_fee_payment tfp " +
        "  JOIN team t ON tfp.team_uid = t.uid " +
        "  LEFT JOIN user u ON tfp.user_uid = u.uid " +
        "  WHERE tfp.status = 'PAID' " +
        "    AND (:teamName IS NULL OR t.name LIKE CONCAT('%', :teamName, '%')) " +
        "    AND tfp.paid_date BETWEEN :startDate AND :endDate " +
        ") combined " +
        "ORDER BY createdDate DESC",
        countQuery =
        "SELECT COUNT(*) FROM (" +
        "  SELECT ct.uid AS uid " +
        "  FROM cash_transaction ct " +
        "  JOIN futsal_match fm ON ct.reference_uid = fm.uid " +
        "  JOIN team t ON fm.host_team_uid = t.uid " +
        "  WHERE ct.type = 'USE' AND ct.reference_type = 'MATCH' " +
        "    AND fm.status = 'COMPLETED' " +
        "    AND fm.match_date <= DATE_SUB(CURDATE(), INTERVAL :days DAY) " +
        "    AND (:teamName IS NULL OR t.name LIKE CONCAT('%', :teamName, '%')) " +
        "    AND ct.created_date BETWEEN :startDate AND :endDate " +
        "  UNION ALL " +
        "  SELECT tfp.uid AS uid " +
        "  FROM team_fee_payment tfp " +
        "  JOIN team t ON tfp.team_uid = t.uid " +
        "  WHERE tfp.status = 'PAID' " +
        "    AND (:teamName IS NULL OR t.name LIKE CONCAT('%', :teamName, '%')) " +
        "    AND tfp.paid_date BETWEEN :startDate AND :endDate " +
        ") combined")
    Page<Object[]> getDetailItemsRaw(
        @Param("teamName") String teamName,
        @Param("startDate") String startDate,
        @Param("endDate") String endDate,
        @Param("days") int days,
        Pageable pageable);
}
