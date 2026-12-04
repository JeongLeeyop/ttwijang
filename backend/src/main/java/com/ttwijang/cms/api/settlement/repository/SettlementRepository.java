package com.ttwijang.cms.api.settlement.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ttwijang.cms.entity.Settlement;

/**
 * 정산 대상 4종(매치 참가비 · 월 회비 · 가입비 · 광고비)을 UNION으로 합쳐 집계한다.
 * 각 행에는 구분값 itemType('MATCH' | 'MONTHLY_FEE' | 'JOIN_FEE' | 'SPONSORSHIP')이 붙는다 — 관리자 화면의 필터/통계 기준.
 * 값을 바꾸면 SettlementDto.ItemType, admin 정산 화면의 라벨도 같이 바꿀 것.
 *
 * 정산서는 settlement_item(원장)에 담긴 건으로만 금액이 정해진다(2026-10). "어느 달 정산"이냐는
 * settleDate(귀속일) 기준이며, 정산서 생성 시점에 **아직 원장에 없는 정산 가능 건 중 귀속일이 그 달 말 이전인 것 전부**를
 * 담는다 — 늦게 정산 가능해진 건(경기 완료 처리가 늦은 매치 등)은 다음 달 정산서로 넘어가고, 이미 담긴 건은 다시 담기지 않는다.
 */
public interface SettlementRepository extends JpaRepository<Settlement, String> {

    /**
     * 월 회비 중 이니시스 테스트 MID(INIBillTst) 거래 제외 — 테스트 모드(inicis.billing-test-mode)로 승인된
     * 건은 당일 자정 자동 취소돼 실제 입금이 없는데, 우리 DB엔 PAID로 남아 팀 정산액에 잡혔다(2026-10).
     * 이니시스 tid가 "INIAPICARD" + MID + 시각 형식이라 tid에 MID가 들어있다.
     */
    String EXCLUDE_TEST_BILLING =
        "(tfp.toss_payment_key IS NULL OR tfp.toss_payment_key NOT LIKE '%INIBillTst%')";

    /** 매치 참가비가 정산 가능해지는 조건 — 경기 완료 + :days일 경과 */
    String MATCH_ELIGIBLE =
        "AND fm.status = 'COMPLETED' AND fm.match_date <= DATE_SUB(CURDATE(), INTERVAL :days DAY) ";

    /*
     * 공통 컬럼: teamUid, teamName, stadiumName, matchDate, userName, amount, createdDate, itemType,
     *           sourceType, sourceUid, settleDate
     *  - sourceType/sourceUid: 원장(settlement_item) 키. CASH → cash_transaction.uid, TEAM_FEE → team_fee_payment.uid
     *  - settleDate: 어느 달 정산에 귀속되는지 정하는 날짜. 매치는 **경기일**, 나머지는 결제일.
     *    (2026-10 이전엔 매치도 결제일 기준이라, 9월에 결제한 10월 경기 참가비는 9월 정산 때는 경기 전이라 빠지고
     *     10월 정산 때는 결제월이 9월이라 빠져서 **영영 정산되지 않았다**)
     * 매치가 아닌 항목은 stadiumName 자리에 항목명('월 회비'/'가입비')을 넣는다.
     */
    String MATCH_USE_SELECT =
        "SELECT fm.host_team_uid AS teamUid, t.name AS teamName, fm.stadium_name AS stadiumName, " +
        "  DATE_FORMAT(fm.match_date, '%Y-%m-%d') AS matchDate, u.actual_name AS userName, " +
        "  ct.amount AS amount, ct.created_date AS createdDate, 'MATCH' AS itemType, " +
        "  'CASH' AS sourceType, ct.uid AS sourceUid, fm.match_date AS settleDate " +
        "FROM cash_transaction ct " +
        "JOIN futsal_match fm ON ct.reference_uid = fm.uid " +
        "JOIN team t ON fm.host_team_uid = t.uid " +
        "LEFT JOIN user u ON ct.user_uid = u.uid " +
        "WHERE ct.type = 'USE' AND ct.reference_type = 'MATCH' ";

    /**
     * 매치 신청 취소 환불 — 음수로 상계한다. 신청 취소(MatchService.cancelMyApplication)는 USE 행을 그대로 두고
     * REFUND 행을 따로 남기므로, 이걸 빼지 않으면 **취소하고 돌려받은 참가비까지 팀에 지급된다.**
     * 매치 자체 취소는 fm.status가 CANCELLED라 USE/REFUND 둘 다 정산 대상이 아니다.
     */
    String MATCH_REFUND_SELECT =
        "SELECT fm.host_team_uid, t.name, CONCAT(fm.stadium_name, ' (신청 취소 환불)'), " +
        "  DATE_FORMAT(fm.match_date, '%Y-%m-%d'), u.actual_name, " +
        "  -ct.amount, ct.created_date, 'MATCH', 'CASH', ct.uid, fm.match_date " +
        "FROM cash_transaction ct " +
        "JOIN futsal_match fm ON ct.reference_uid = fm.uid " +
        "JOIN team t ON fm.host_team_uid = t.uid " +
        "LEFT JOIN user u ON ct.user_uid = u.uid " +
        "WHERE ct.type = 'REFUND' AND ct.reference_type = 'MATCH' ";

    String MONTHLY_FEE_SELECT =
        "SELECT tfp.team_uid, t.name, '월 회비', DATE_FORMAT(tfp.paid_date, '%Y-%m-%d'), u.actual_name, " +
        "  tfp.amount, tfp.paid_date, 'MONTHLY_FEE', 'TEAM_FEE', tfp.uid, tfp.paid_date " +
        "FROM team_fee_payment tfp " +
        "JOIN team t ON tfp.team_uid = t.uid " +
        "LEFT JOIN user u ON tfp.user_uid = u.uid " +
        "WHERE tfp.status = 'PAID' AND " + EXCLUDE_TEST_BILLING + " ";

    // 가입비는 캐시 차감이라 reference_uid에 teamUid가 그대로 들어있음(매치처럼 중간 조인 불필요)
    String JOIN_FEE_SELECT =
        "SELECT ct.reference_uid, t.name, '가입비', DATE_FORMAT(ct.created_date, '%Y-%m-%d'), u.actual_name, " +
        "  ct.amount, ct.created_date, 'JOIN_FEE', 'CASH', ct.uid, ct.created_date " +
        "FROM cash_transaction ct " +
        "JOIN team t ON ct.reference_uid = t.uid " +
        "LEFT JOIN user u ON ct.user_uid = u.uid " +
        "WHERE ct.type = 'USE' AND ct.reference_type = 'TEAM_JOIN_FEE' ";

    /**
     * 팀 광고비(후원, CashService.sponsorTeam) — reference_uid가 곧 teamUid. 결제일 기준, 유예 없음(환불 경로 없음).
     * 2026-11 전까지는 정산 대상이 아니라 뛰장 수익으로 남았다. 그 이전 결제분은 소급하지 않기로 해서
     * **2026-11-01 이후 결제분만** 담는다(사용자 결정 2026-11-17). 이 날짜를 바꾸면 과거 광고비가 한꺼번에 정산된다.
     */
    String SPONSORSHIP_SELECT =
        "SELECT ct.reference_uid, t.name, '광고비', DATE_FORMAT(ct.created_date, '%Y-%m-%d'), u.actual_name, " +
        "  ct.amount, ct.created_date, 'SPONSORSHIP', 'CASH', ct.uid, ct.created_date " +
        "FROM cash_transaction ct " +
        "JOIN team t ON ct.reference_uid = t.uid " +
        "LEFT JOIN user u ON ct.user_uid = u.uid " +
        "WHERE ct.type = 'USE' AND ct.reference_type = 'SPONSORSHIP' AND ct.created_date >= '2026-11-01' ";

    /** 지금 정산 가능한 건 전체 (원장 포함 여부 무관) — :days 파라미터 필요 */
    String SETTLEMENT_ITEMS =
        MATCH_USE_SELECT + MATCH_ELIGIBLE +
        "UNION ALL " + MATCH_REFUND_SELECT + MATCH_ELIGIBLE +
        "UNION ALL " + MONTHLY_FEE_SELECT +
        "UNION ALL " + JOIN_FEE_SELECT +
        "UNION ALL " + SPONSORSHIP_SELECT;

    /** 정산 가능 조건 없이 전체 — 이미 정산서에 담긴 건을 보여줄 때만 쓴다(:days 불필요) */
    String ALL_ITEMS =
        MATCH_USE_SELECT +
        "UNION ALL " + MATCH_REFUND_SELECT +
        "UNION ALL " + MONTHLY_FEE_SELECT +
        "UNION ALL " + JOIN_FEE_SELECT +
        "UNION ALL " + SPONSORSHIP_SELECT;

    /** 정산 가능 + 아직 어떤 정산서에도 담기지 않은 건, 귀속일이 :periodEnd(다음 달 1일, 미포함) 이전 */
    String SETTLEMENT_ITEMS_FROM = "FROM (" + SETTLEMENT_ITEMS + ") combined ";

    String UNSETTLED_CONDITION =
        "WHERE combined.settleDate < :periodEnd " +
        "  AND NOT EXISTS (SELECT 1 FROM settlement_item si " +
        "    WHERE si.source_type = combined.sourceType AND si.source_uid = combined.sourceUid) ";

    String UNSETTLED_UNTIL = SETTLEMENT_ITEMS_FROM + UNSETTLED_CONDITION;

    /** 건별 내역 탭 공통 조건 — 기간 + 팀명(선택). itemType 필터는 통계에는 걸지 않으므로 따로 붙인다. */
    String ITEMS_IN_RANGE =
        "FROM (" + SETTLEMENT_ITEMS + ") combined " +
        "WHERE combined.createdDate BETWEEN :startDate AND :endDate " +
        "  AND (:teamName IS NULL OR combined.teamName LIKE CONCAT('%', :teamName, '%')) ";

    String ITEM_TYPE_FILTER = "AND (:itemType IS NULL OR combined.itemType = :itemType) ";

    /** 모달/정산서 상세 컬럼 — toItemResponse 순서 */
    String ITEM_COLUMNS =
        "SELECT combined.teamName, combined.stadiumName, combined.matchDate, combined.userName, " +
        "  combined.amount, combined.createdDate, combined.itemType ";

    Optional<Settlement> findByTeamUidAndPeriod(String teamUid, String period);

    List<Settlement> findByPeriod(String period);

    List<Settlement> findByStatusIn(Collection<Settlement.SettlementStatus> statuses);

    List<Settlement> findByTeamUidAndStatusIn(String teamUid, Collection<Settlement.SettlementStatus> statuses);

    Page<Settlement> findAllByOrderByCreatedDateDesc(Pageable pageable);

    /**
     * 상태 전이를 조건부 UPDATE로 원자적으로 한다 — 관리자 두 명이 동시에 "지급"을 눌러도 한 명만 성공(1 반환).
     * 지급 요청 전 PENDING/FAILED → REQUESTING 전환에 쓴다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Settlement s SET s.status = :to WHERE s.uid = :uid AND s.status IN :from")
    int transitionStatus(@Param("uid") String uid,
                         @Param("from") Collection<Settlement.SettlementStatus> from,
                         @Param("to") Settlement.SettlementStatus to);

    /**
     * 정산서 행 쓰기 잠금 — 정산서 취소가 상태 확인~삭제 사이에 지급 요청(transitionStatus)과 엇갈리지 않게.
     * 잠금 읽기라 REPEATABLE READ 스냅샷이 아니라 최신 커밋을 본다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Settlement s WHERE s.uid = :uid")
    Optional<Settlement> findByUidForUpdate(@Param("uid") String uid);

    /** transitionStatus + 지급 요청 ID 일치 조건 — 응답이 늦게 온 옛 요청이 새 요청 상태를 바꾸지 못하게 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Settlement s SET s.status = :to WHERE s.uid = :uid AND s.status = :from AND s.payoutRequestId = :requestId")
    int transitionIfRequest(@Param("uid") String uid,
                            @Param("requestId") String requestId,
                            @Param("from") Settlement.SettlementStatus from,
                            @Param("to") Settlement.SettlementStatus to);

    /** 상태가 :status일 때만 결과 메시지를 바꾼다 — 엔티티 save로 덮으면 그 사이 바뀐 상태를 되돌릴 수 있어서 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Settlement s SET s.payoutResultMsg = :msg WHERE s.uid = :uid AND s.status = :status")
    int updateResultMsgIfStatus(@Param("uid") String uid,
                                @Param("status") Settlement.SettlementStatus status,
                                @Param("msg") String msg);

    /**
     * 아직 정산서가 없는 팀의 집계 — 정산 가능 + 미정산 + 귀속일 < :periodEnd.
     * 컬럼 0~6(teamUid … itemCount)은 순서를 바꾸지 말 것. 7~14는 구분별 금액/건수.
     * 건수는 결제 건(양수)만 센다 — 환불(음수) 행은 금액에서만 빠진다.
     */
    @Query(nativeQuery = true, value =
        "SELECT combined.teamUid AS teamUid, t.name AS teamName, " +
        "  t.owner_uid AS ownerUid, t.refund_bank_name AS bankName, t.refund_bank_account AS bankAccount, " +
        "  SUM(combined.amount) AS totalAmount, SUM(CASE WHEN combined.amount > 0 THEN 1 ELSE 0 END) AS itemCount, " +
        "  SUM(CASE WHEN combined.itemType = 'MATCH' THEN combined.amount ELSE 0 END) AS matchAmount, " +
        "  SUM(CASE WHEN combined.itemType = 'MATCH' AND combined.amount > 0 THEN 1 ELSE 0 END) AS matchCount, " +
        "  SUM(CASE WHEN combined.itemType = 'MONTHLY_FEE' THEN combined.amount ELSE 0 END) AS monthlyFeeAmount, " +
        "  SUM(CASE WHEN combined.itemType = 'MONTHLY_FEE' THEN 1 ELSE 0 END) AS monthlyFeeCount, " +
        "  SUM(CASE WHEN combined.itemType = 'JOIN_FEE' THEN combined.amount ELSE 0 END) AS joinFeeAmount, " +
        "  SUM(CASE WHEN combined.itemType = 'JOIN_FEE' THEN 1 ELSE 0 END) AS joinFeeCount, " +
        "  SUM(CASE WHEN combined.itemType = 'SPONSORSHIP' THEN combined.amount ELSE 0 END) AS sponsorshipAmount, " +
        "  SUM(CASE WHEN combined.itemType = 'SPONSORSHIP' THEN 1 ELSE 0 END) AS sponsorshipCount " +
        SETTLEMENT_ITEMS_FROM + "JOIN team t ON combined.teamUid = t.uid " + UNSETTLED_CONDITION +
        "GROUP BY combined.teamUid, t.name, t.owner_uid, t.refund_bank_name, t.refund_bank_account")
    List<Object[]> getUnsettledSummaryRaw(@Param("periodEnd") String periodEnd, @Param("days") int days);

    /** 정산서별 구분별 금액/건수 — 컬럼: settlementUid, itemType, amount, count(양수 건) */
    @Query(nativeQuery = true, value =
        "SELECT si.settlement_uid, si.item_type, SUM(si.amount), SUM(CASE WHEN si.amount > 0 THEN 1 ELSE 0 END) " +
        "FROM settlement_item si JOIN settlement s ON s.uid = si.settlement_uid " +
        "WHERE s.period = :period " +
        "GROUP BY si.settlement_uid, si.item_type")
    List<Object[]> getSettledTypeSumsRaw(@Param("period") String period);

    /** 아직 정산서가 없는 팀의 건별 내역 (모달) */
    @Query(nativeQuery = true, value =
        ITEM_COLUMNS + UNSETTLED_UNTIL +
        "  AND combined.teamUid = :teamUid " +
        "ORDER BY combined.createdDate DESC")
    List<Object[]> getUnsettledItemsRaw(
        @Param("teamUid") String teamUid,
        @Param("periodEnd") String periodEnd,
        @Param("days") int days);

    /** 정산서에 담긴 건별 내역 (모달) — 원장 기준이라 정산 가능 조건과 무관하게 그대로 보여준다 */
    @Query(nativeQuery = true, value =
        ITEM_COLUMNS +
        "FROM (" + ALL_ITEMS + ") combined " +
        "JOIN settlement_item si ON si.source_type = combined.sourceType AND si.source_uid = combined.sourceUid " +
        "WHERE si.settlement_uid = :settlementUid " +
        "ORDER BY combined.createdDate DESC")
    List<Object[]> getSettledItemsRaw(@Param("settlementUid") String settlementUid);

    /**
     * 정산서에 미정산 건을 담는다. 반드시 정산서 저장과 같은 트랜잭션에서 호출하고, 직후 sumItems로 금액을 다시 읽을 것.
     * 동시에 같은 건을 담으려 하면 uk_settlement_item_source 위반으로 트랜잭션이 롤백된다(이중 정산 방지).
     */
    @Modifying
    @Query(nativeQuery = true, value =
        "INSERT INTO settlement_item (settlement_uid, source_type, source_uid, item_type, amount) " +
        "SELECT :settlementUid, combined.sourceType, combined.sourceUid, combined.itemType, combined.amount " +
        UNSETTLED_UNTIL +
        "  AND combined.teamUid = :teamUid")
    int insertItems(
        @Param("settlementUid") String settlementUid,
        @Param("teamUid") String teamUid,
        @Param("periodEnd") String periodEnd,
        @Param("days") int days);

    /** 원장 합계 — 컬럼: SUM(amount), 결제 건수(양수), 전체 행 수 */
    @Query(nativeQuery = true, value =
        "SELECT COALESCE(SUM(amount), 0), COALESCE(SUM(CASE WHEN amount > 0 THEN 1 ELSE 0 END), 0), COUNT(*) " +
        "FROM settlement_item WHERE settlement_uid = :settlementUid")
    List<Object[]> sumItemsRaw(@Param("settlementUid") String settlementUid);

    /** 정산서 취소 시 담긴 건을 풀어준다 → 다음 정산서에 다시 담길 수 있다 */
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM settlement_item WHERE settlement_uid = :settlementUid")
    int deleteItems(@Param("settlementUid") String settlementUid);

    /**
     * 건별 내역 조회 (탭) — 기간 + 팀명/구분 필터 + 정렬.
     * 정렬은 Pageable sort가 아니라 :orderBy로 받는다 — 네이티브 쿼리에 Pageable sort를 넘기면 Spring이
     * 엔티티 속성명으로 ORDER BY를 덧붙여 SQL이 깨진다. (orderBy: DATE_DESC(기본) | DATE_ASC | AMOUNT_DESC | AMOUNT_ASC)
     */
    @Query(nativeQuery = true, value =
        ITEM_COLUMNS +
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

    /** 건별 내역 탭 상단 통계 — 같은 기간/팀명 조건에서 구분별 결제 건수(양수)·순금액. 컬럼: itemType, itemCount, totalAmount */
    @Query(nativeQuery = true, value =
        "SELECT combined.itemType, SUM(CASE WHEN combined.amount > 0 THEN 1 ELSE 0 END), COALESCE(SUM(combined.amount), 0) " +
        ITEMS_IN_RANGE +
        "GROUP BY combined.itemType")
    List<Object[]> getItemStatsRaw(
        @Param("teamName") String teamName,
        @Param("startDate") String startDate,
        @Param("endDate") String endDate,
        @Param("days") int days);
}
