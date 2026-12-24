package com.ttwijang.cms.api.teamfee.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ttwijang.cms.entity.TeamFeePayment;

public interface TeamFeePaymentRepository extends JpaRepository<TeamFeePayment, String> {

    /**
     * 같은 달 재시도 시 기존 row를 갱신하기 위한 조회. 과거 동시 요청으로 같은 달 row가 2건 생긴
     * 데이터가 있어(2026-10) 단건 조회로 두면 예외가 나므로 최신 1건만 본다.
     */
    Optional<TeamFeePayment> findFirstBySubscriptionUidAndPeriodOrderByCreatedDateDesc(
            String subscriptionUid, String period);

    /**
     * 이 회원이 이 팀에 해당 월 회비를 이미 냈는지 — 구독(subscription) 단위가 아니라 팀+회원 단위.
     * 해지 후 같은 달에 재등록하면 구독 row가 새로 생기므로 구독 단위로만 보면 같은 달을 또 청구한다.
     */
    boolean existsByTeamUidAndUserUidAndPeriodAndStatus(
            String teamUid, String userUid, String period, TeamFeePayment.PaymentStatus status);

    List<TeamFeePayment> findTop12BySubscriptionUidOrderByCreatedDateDesc(String subscriptionUid);

    /** 팀원 회비 현황의 마지막 납부 — 재구독으로 구독 row가 여러 개일 수 있어 팀+회원 단위로 조회 */
    Optional<TeamFeePayment> findTopByTeamUidAndUserUidAndStatusOrderByPaidDateDesc(
            String teamUid, String userUid, TeamFeePayment.PaymentStatus status);
}
