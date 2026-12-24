package com.ttwijang.cms.api.payment.repository;

import java.util.Optional;

import com.ttwijang.cms.entity.PaymentRequest;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRequestRepository extends JpaRepository<PaymentRequest, Integer> {
    Optional<PaymentRequest> findByOrderId(String orderId);

    /**
     * 결제 승인 콜백 직렬화용 행 잠금. 같은 주문의 콜백이 동시에 두 번 와도(P_NEXT_URL 재전송, 새로고침)
     * 하나씩 처리되어, 뒤의 요청은 status=1을 보고 충전하지 않는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentRequest p WHERE p.orderId = :orderId")
    Optional<PaymentRequest> findByOrderIdForUpdate(@Param("orderId") String orderId);

    /**
     * 결제 완료(status=1) 여부 확인 — 팀 가입비 납부 여부 판단에 사용.
     * 별도 납부 테이블을 두지 않고 PaymentRequest를 단일 원천으로 씀.
     */
    boolean existsByUserUidAndPurposeAndReferenceUidAndStatus(
            String userUid, PaymentRequest.PaymentPurpose purpose, String referenceUid, int status);
}
