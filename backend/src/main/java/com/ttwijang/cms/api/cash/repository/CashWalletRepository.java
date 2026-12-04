package com.ttwijang.cms.api.cash.repository;

import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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
     * 잔액을 바꾸는 모든 경로(충전·사용·환급·충전 환불·관리자 조정·소멸·탈퇴)는 이 잠금을 먼저 잡는다(SELECT ... FOR UPDATE).
     * 잠금이 없으면 같은 잔액으로 동시에 들어온 요청이 둘 다 잔액 검사를 통과해 초과 사용되거나,
     * "충전 환불"과 "그 캐시로 결제"가 동시에 성공해 카드 환불 + 캐시 사용이 둘 다 일어난다.
     * 잠금 순서는 항상 지갑 → lot(CashTransaction) — 순서를 바꾸면 교착 상태가 생길 수 있다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM CashWallet w WHERE w.userUid = :userUid")
    Optional<CashWallet> findByUserUidForUpdate(@Param("userUid") String userUid);

    /** 소멸 배치용 — findByUserUidForUpdate와 같은 잠금을 지갑 uid로 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM CashWallet w WHERE w.uid = :uid")
    Optional<CashWallet> findByUidForUpdate(@Param("uid") String uid);
}
