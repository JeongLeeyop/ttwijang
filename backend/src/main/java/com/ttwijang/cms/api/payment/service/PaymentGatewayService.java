package com.ttwijang.cms.api.payment.service;

import java.util.Map;

/**
 * PG사에 관계없이 결제 승인을 처리하는 인터페이스.
 * 콜백 파라미터를 그대로 Map으로 받아 PG별로 알아서 해석하게 함 — PG마다 콜백 필드명이
 * 완전히 다르므로(Toss: paymentKey/orderId/amount, 이니시스: P_STATUS/P_AUTH_TID/P_OID/P_AMT 등)
 * 공통 필드로 강제로 맞추지 않음.
 */
public interface PaymentGatewayService {
    void confirmPayment(Map<String, String> callbackParams) throws Exception;
}
