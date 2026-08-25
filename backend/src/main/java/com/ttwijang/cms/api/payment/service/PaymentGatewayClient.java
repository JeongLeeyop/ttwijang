package com.ttwijang.cms.api.payment.service;

/**
 * PG사에 관계없이 결제 취소(환불)를 호출하는 인터페이스.
 * CashService가 이 타입으로 의존해서, PG 전환 시 구현체(TossApiClient)만
 * 새 PG용으로 교체하면 되도록 분리했음.
 */
public interface PaymentGatewayClient {
    void cancelPayment(String paymentKey, String cancelReason);
}
