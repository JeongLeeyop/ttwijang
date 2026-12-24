package com.ttwijang.cms.api.cash.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ttwijang.cms.entity.CashTransaction;

@Repository
public interface CashTransactionRepository extends JpaRepository<CashTransaction, String>, QuerydslPredicateExecutor<CashTransaction> {

    Page<CashTransaction> findByWalletUid(String walletUid, Pageable pageable);

    List<CashTransaction> findByWalletUidAndType(String walletUid, CashTransaction.TransactionType type);

    @Query("SELECT ct FROM CashTransaction ct WHERE ct.walletUid = :walletUid AND ct.createdDate BETWEEN :startDate AND :endDate")
    Page<CashTransaction> findByWalletUidAndDateRange(
            @Param("walletUid") String walletUid,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            Pageable pageable);

    @Query("SELECT SUM(ct.amount) FROM CashTransaction ct WHERE ct.walletUid = :walletUid AND ct.type = :type")
    Long sumAmountByWalletUidAndType(@Param("walletUid") String walletUid, @Param("type") CashTransaction.TransactionType type);

    List<CashTransaction> findByReferenceUidAndReferenceTypeAndType(
            String referenceUid, String referenceType, CashTransaction.TransactionType type);

    /**
     * 특정 사용자가 특정 대상에 대해 캐시를 쓴 적이 있는지.
     * 팀 가입비 납부 여부 판정에 사용 — 별도 테이블 없이 이 거래 기록을 단일 원천으로 본다
     * (userUid + USE + 'TEAM_JOIN_FEE' + teamUid).
     */
    boolean existsByUserUidAndTypeAndReferenceTypeAndReferenceUid(
            String userUid, CashTransaction.TransactionType type, String referenceType, String referenceUid);

    Page<CashTransaction> findByUserUid(String userUid, Pageable pageable);

    /** 관리자 사용내역 — 유형 필터(서버에서 걸러야 페이지·건수가 맞는다) */
    Page<CashTransaction> findByUserUidAndType(String userUid, CashTransaction.TransactionType type, Pageable pageable);

    /** 관리자 소멸 내역 조회 — 기간 필터(소멸 처리 일시 기준) */
    Page<CashTransaction> findByTypeAndCreatedDateBetween(CashTransaction.TransactionType type,
            LocalDateTime startDate, LocalDateTime endDate, Pageable pageable);

    // ── 소멸 관리(lot) 관련 ──
    // 캐시가 적립되는 건(CHARGE/EARN)은 각각 자기 소멸일을 가진 "lot"이며, 사용 시 소멸이 임박한
    // 것부터 차감함. 자세한 배경은 CashTransaction 엔티티 주석과 cash/CLAUDE.md 참고.

    /** 아직 소진되지 않았고 소멸되지 않은 lot — 소멸 임박순(FIFO)으로 차감하기 위해 정렬 */
    @Query("SELECT ct FROM CashTransaction ct WHERE ct.walletUid = :walletUid "
            + "AND ct.remainingAmount > 0 AND ct.expireDate IS NOT NULL AND ct.expireDate > :now "
            + "ORDER BY ct.expireDate ASC")
    List<CashTransaction> findActiveLots(@Param("walletUid") String walletUid, @Param("now") LocalDateTime now);

    /**
     * findActiveLots + 행 잠금. 잔액 검증·차감·복원은 반드시 이걸로 읽는다 — 잠금 읽기는 트랜잭션 스냅샷이 아니라
     * 최신 커밋을 보므로, 바깥 트랜잭션(REPEATABLE READ)이 먼저 시작돼 있어도 다른 요청이 방금 쓴 lot을 놓치지 않는다.
     * 호출 전에 지갑 잠금(CashWalletRepository.findByUserUidForUpdate)을 먼저 잡을 것.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ct FROM CashTransaction ct WHERE ct.walletUid = :walletUid "
            + "AND ct.remainingAmount > 0 AND ct.expireDate IS NOT NULL AND ct.expireDate > :now "
            + "ORDER BY ct.expireDate ASC")
    List<CashTransaction> findActiveLotsForUpdate(@Param("walletUid") String walletUid, @Param("now") LocalDateTime now);

    /** 충전 환불 대상 건 잠금 — 같은 충전 건 환불이 동시에 두 번 처리되지 않게 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ct FROM CashTransaction ct WHERE ct.uid = :uid")
    Optional<CashTransaction> findByUidForUpdate(@Param("uid") String uid);

    /** 실제로 사용 가능한 잔액 — 소멸일이 지났지만 아직 배치가 처리하지 않은 금액은 제외됨 */
    @Query("SELECT COALESCE(SUM(ct.remainingAmount), 0) FROM CashTransaction ct WHERE ct.walletUid = :walletUid "
            + "AND ct.remainingAmount > 0 AND ct.expireDate IS NOT NULL AND ct.expireDate > :now")
    int sumUsableBalance(@Param("walletUid") String walletUid, @Param("now") LocalDateTime now);

    /** 소멸 처리 대상 — 소멸일이 지났는데 잔액이 남아있는 lot */
    @Query("SELECT ct FROM CashTransaction ct WHERE ct.remainingAmount > 0 "
            + "AND ct.expireDate IS NOT NULL AND ct.expireDate <= :now")
    List<CashTransaction> findLotsToExpire(@Param("now") LocalDateTime now);

    /** 회원 탈퇴 시 소멸 대상 — 소멸일과 무관하게 잔여가 남은 모든 lot */
    List<CashTransaction> findByWalletUidAndRemainingAmountGreaterThan(String walletUid, Integer remainingAmount);

    /** 소멸 예정 알림 발송 표시 — 다른 컬럼(remainingAmount 등)을 건드리지 않도록 이 컬럼만 갱신 */
    @Modifying
    @Query("UPDATE CashTransaction ct SET ct.expireNoticeSent = true WHERE ct.uid = :uid")
    int markExpireNoticeSent(@Param("uid") String uid);

    /** 소멸 예정 사전 알림 대상 */
    @Query("SELECT ct FROM CashTransaction ct WHERE ct.remainingAmount > 0 AND ct.expireNoticeSent = false "
            + "AND ct.expireDate IS NOT NULL AND ct.expireDate <= :noticeThreshold AND ct.expireDate > :now")
    List<CashTransaction> findLotsToNotifyExpiry(@Param("noticeThreshold") LocalDateTime noticeThreshold,
            @Param("now") LocalDateTime now);
}
