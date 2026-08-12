package com.ttwijang.cms.api.teamfee.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ttwijang.cms.entity.TeamFeePayment;

public interface TeamFeePaymentRepository extends JpaRepository<TeamFeePayment, String> {

    Optional<TeamFeePayment> findBySubscriptionUidAndPeriod(String subscriptionUid, String period);
}
