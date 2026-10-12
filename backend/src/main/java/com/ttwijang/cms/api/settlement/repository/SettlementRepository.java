package com.ttwijang.cms.api.settlement.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ttwijang.cms.entity.Settlement;

/**
 * 정산 대상 3종(매치 참가비 · 월 회비 · 가입비)을 UNION으로 합쳐 집계한다.
 * 각 행에는 구분값 itemType('MATCH' | 'MONTHLY_FEE' | 'JOIN_FEE')이 붙는다 — 관리자 화면의 필터/통계 기준.
 * 값을 바꾸면 SettlementDto.ItemType, admin 정산 화면의 라벨도 같이 바꿀 것.
 */
public interface SettlementRepository extends JpaRepository<Settlement, String> {

    /**
     * 월 회비 중 이니시스 테스트 MID(INIBillTst) 거래 제외 — 테스트 모드(inicis.billing-test-mode)로 승인된
     * 건은 당일 자정 자동 취소돼 실제 입금이 없는데, 우리 DB엔 PAID로 남아 팀 정산액에 잡혔다(2026-10).
     * 이니시스 tid가 "INIAPICARD" + MID + 시각 형식이라 tid에 MID가 들어있다.
     */
    String EXCLUDE_TEST_BILLING =
        "(tfp.toss_payment_key IS NULL OR tfp.toss_payment_key NOT LIKE '%INIBillTst%')";

    /**
     * 정산 대상 건 전체 (팀 필터·기간 필터 없음) — 컬럼:
     * teamUid, teamName, stadiumName, matchDate, userName, amount, createdDate, itemType
     *  1. 매치 참가비 (캐시 USE/MATCH) — 경기 완료 후 :days일 경과한 건만
     *  2. 월 회비 정기결제 (team_fee_payment PAID, 테스트 MID 제외) — 유예 없음
     *  3. 팀 가입비 (캐시 USE/TEAM_JOIN_FEE) — 유예 없음, 2026-09 추가
     * 매치가 아닌 항목은 stadiumName 자리에 항목명('월 회비'/'가입비')을 넣는다.
     */
    String SETTLEMENT_ITEMS =
        "SELECT fm.host_team_uid AS teamUid, t.name AS teamName, fm.stadium_name AS stadiumName, " +
        "  DATE_FORMAT(fm.match_date, '%Y-%m-%d') AS matchDate, u.actual_name AS userName, " +
        "  ct.amount AS amount, ct.created_date AS createdDate, 'MATCH' AS itemType " +
        "FROM cash_transaction ct " +
        "JOIN futsal_match fm ON ct.reference_uid = fm.uid " +
        "JOIN team t ON fm.host_team_uid = t.uid " +
        "LEFT JOIN user u ON ct.user_uid = u.uid " +
        "WHERE ct.type = 'USE' AND ct.reference_type = 'MATCH' " +
        "  AND fm.status = 'COMPLETED' " +
        "  AND fm.match_date <= DATE_SUB(CURDATE(), INTERVAL :days DAY) " +
        "UNION ALL " +
        "SELECT tfp.team_uid AS teamUid, t.name AS teamName, '월 회비' AS stadiumName, " +
        "  DATE_FORMAT(tfp.paid_date, '%Y-%m-%d') AS matchDate, u.actual_name AS userName, " +
        "  tfp.amount AS amount, tfp.paid_date AS createdDate, 'MONTHLY_FEE' AS itemType " +
        "FROM team_fee_payment tfp " +
        "JOIN team t ON tfp.team_uid = t.uid " +
        "LEFT JOIN user u ON tfp.user_uid = u.uid " +
        "WHERE tfp.status = 'PAID' AND " + EXCLUDE_TEST_BILLING + " " +
        "UNION ALL " +
        // 가입비는 캐시 차감이라 reference_uid에 teamUid가 그대로 들어있음(매치처럼 중간 조인 불필요)
        "SELECT ct.reference_uid AS teamUid, t.name AS teamName, '가입비' AS stadiumName, " +
        "  DATE_FORMAT(ct.created_date, '%Y-%m-%d') AS matchDate, u.actual_name AS userName, " +
        "  ct.amount AS amount, ct.created_date AS createdDate, 'JOIN_FEE' AS itemType " +
        "FROM cash_transaction ct " +
        "JOIN team t ON ct.reference_uid = t.uid " +
        "LEFT JOIN user u ON ct.user_uid = u.uid " +
        "WHERE ct.type = 'USE' AND ct.reference_type = 'TEAM_JOIN_FEE'";

    /** 건별 내역 탭 공통 조건 — 기간 + 팀명(선택). itemType 필터는 통계에는 걸지 않으므로 따로 붙인다. */
    String ITEMS_IN_RANGE =
        "FROM (" + SETTLEMENT_ITEMS + ") combined " +
        "WHERE combined.createdDate BETWEEN :startDate AND :endDate " +
        "  AND (:teamName IS NULL OR combined.teamName LIKE CONCAT('%', :teamName, '%')) ";

    String ITEM_TYPE_FILTER = "AND (:itemType IS NULL OR combined.itemType = :itemType) ";

    Optional<Settlement> findByTeamUidAndPeriod(String teamUid, String period);

    Page<Settlement> findAllByOrderByCreatedDateDesc(Pageable pageable);

    /**
     * 월별 팀별 정산 집계.
     * 컬럼 0~6(teamUid … itemCount)은 정산서 생성(createSettlement, 자동 생성 배치)도 읽으므로 순서를 바꾸지 말 것.
     * 7~12는 구분별 금액/건수(매치 · 월 회비 · 가입비).
     */
    @Query(nativeQuery = true, value =
        "SELECT combined.teamUid AS teamUid, t.name AS teamName, " +
        "  t.owner_uid AS ownerUid, t.refund_bank_name AS bankName, t.refund_bank_account AS bankAccount, " +
        "  SUM(combined.amount) AS totalAmount, COUNT(*) AS itemCount, " +
        "  SUM(CASE WHEN combined.itemType = 'MATCH' THEN combined.amount ELSE 0 END) AS matchAmount, " +
        "  SUM(CASE WHEN combined.itemType = 'MATCH' THEN 1 ELSE 0 END) AS matchCount, " +
        "  SUM(CASE WHEN combined.itemType = 'MONTHLY_FEE' THEN combined.amount ELSE 0 END) AS monthlyFeeAmount, " +
        "  SUM(CASE WHEN combined.itemType = 'MONTHLY_FEE' THEN 1 ELSE 0 END) AS monthlyFeeCount, " +
        "  SUM(CASE WHEN combined.itemType = 'JOIN_FEE' THEN combined.amount ELSE 0 END) AS joinFeeAmount, " +
        "  SUM(CASE WHEN combined.itemType = 'JOIN_FEE' THEN 1 ELSE 0 END) AS joinFeeCount " +
        "FROM (" + SETTLEMENT_ITEMS + ") combined " +
        "JOIN team t ON combined.teamUid = t.uid " +
        "WHERE DATE_FORMAT(combined.createdDate, '%Y-%m') = :period " +
        "GROUP BY combined.teamUid, t.name, t.owner_uid, t.refund_bank_name, t.refund_bank_account")
    List<Object[]> getMonthlyRawSummary(@Param("period") String period, @Param("days") int days);

    /** 월별 특정 팀 건별 내역 (모달용) — 컬럼은 toItemResponse 순서(teamName … itemType). */
    @Query(nativeQuery = true, value =
        "SELECT combined.teamName, combined.stadiumName, combined.matchDate, combined.userName, " +
        "  combined.amount, combined.createdDate, combined.itemType " +
        "FROM (" + SETTLEMENT_ITEMS + ") combined " +
        "WHERE combined.teamUid = :teamUid " +
        "  AND DATE_FORMAT(combined.createdDate, '%Y-%m') = :period " +
        "ORDER BY combined.createdDate DESC")
    List<Object[]> getModalItemsRaw(
        @Param("teamUid") String teamUid,
        @Param("period") String period,
        @Param("days") int days);

    /**
     * 건별 내역 조회 (탭) — 기간 + 팀명/구분 필터 + 정렬.
     * 정렬은 Pageable sort가 아니라 :orderBy로 받는다 — 네이티브 쿼리에 Pageable sort를 넘기면 Spring이
     * 엔티티 속성명으로 ORDER BY를 덧붙여 SQL이 깨진다. (orderBy: DATE_DESC(기본) | DATE_ASC | AMOUNT_DESC | AMOUNT_ASC)
     */
    @Query(nativeQuery = true, value =
        "SELECT combined.teamName, combined.stadiumName, combined.matchDate, combined.userName, " +
        "  combined.amount, combined.createdDate, combined.itemType " +
        ITEMS_IN_RANGE + ITEM_TYPE_FILTER +
        "ORDER BY " +
        "  CASE WHEN :orderBy = 'AMOUNT_DESC' THEN combined.amount END DESC, " +
        "  CASE WHEN :orderBy = 'AMOUNT_ASC' THEN combined.amount END ASC, " +
        "  CASE WHEN :orderBy = 'DATE_ASC' THEN combined.createdDate END ASC, " +
        "  combined.createdDate DESC",
        countQuery = "SELECT COUNT(*) " + ITEMS_IN_RANGE + ITEM_TYPE_FILTER)
    Page<Object[]> getDetailItemsRaw(
        @Param("teamName") String teamName,
        @Param("startDate") String startDate,
        @Param("endDate") String endDate,
        @Param("days") int days,
        @Param("itemType") String itemType,
        @Param("orderBy") String orderBy,
        Pageable pageable);

    /** 건별 내역 탭 상단 통계 — 같은 기간/팀명 조건에서 구분별 건수·금액. 컬럼: itemType, itemCount, totalAmount */
    @Query(nativeQuery = true, value =
        "SELECT combined.itemType, COUNT(*), COALESCE(SUM(combined.amount), 0) " +
        ITEMS_IN_RANGE +
        "GROUP BY combined.itemType")
    List<Object[]> getItemStatsRaw(
        @Param("teamName") String teamName,
        @Param("startDate") String startDate,
        @Param("endDate") String endDate,
        @Param("days") int days);
}
