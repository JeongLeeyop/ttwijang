package com.ttwijang.cms.api.payment.repository;

import java.util.Optional;

import com.ttwijang.cms.entity.PaymentRequest;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRequestRepository extends JpaRepository<PaymentRequest, Integer> {
    Optional<PaymentRequest> findByOrderId(String orderId);

    /**
     * 결제 완료(status=1) 여부 확인 — 팀 가입비 납부 여부 판단에 사용.
     * 별도 납부 테이블을 두지 않고 PaymentRequest를 단일 원천으로 씀.
     */
    boolean existsByUserUidAndPurposeAndReferenceUidAndStatus(
            String userUid, PaymentRequest.PaymentPurpose purpose, String referenceUid, int status);
}
