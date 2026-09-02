package com.ttwijang.cms.api.cash.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ttwijang.cms.entity.CashWallet;

@Repository
public interface CashWalletRepository extends JpaRepository<CashWallet, String>, QuerydslPredicateExecutor<CashWallet> {

    Optional<CashWallet> findByUid(String uid);

    Optional<CashWallet> findByUserUid(String userUid);

    boolean existsByUserUid(String userUid);

    /**
     * 소멸 예정 사전 알림 대상 — 잔액이 남아있고, 소멸일이 알림 기준일 이내로 다가왔으며,
     * 아직 알림을 보내지 않은 지갑.
     */
    @Query("SELECT w FROM CashWallet w WHERE w.balance > 0 AND w.expireNoticeSent = false "
            + "AND w.expireDate IS NOT NULL AND w.expireDate <= :noticeThreshold AND w.expireDate > :now")
    List<CashWallet> findWalletsToNotifyExpiry(@Param("noticeThreshold") LocalDateTime noticeThreshold,
            @Param("now") LocalDateTime now);

    /** 소멸 처리 대상 — 잔액이 남아있고 소멸일이 지난 지갑 */
    @Query("SELECT w FROM CashWallet w WHERE w.balance > 0 "
            + "AND w.expireDate IS NOT NULL AND w.expireDate <= :now")
    List<CashWallet> findWalletsToExpire(@Param("now") LocalDateTime now);
}
