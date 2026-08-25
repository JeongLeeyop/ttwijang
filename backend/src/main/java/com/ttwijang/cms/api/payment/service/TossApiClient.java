package com.ttwijang.cms.api.payment.service;

import java.util.Base64;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Toss Payments 원시 API 호출 전용 클라이언트.
 * CashService가 결제 취소(환불)를 호출할 때 PaymentGatewayService(CashService에 의존)와의
 * 순환 의존을 피하기 위해 별도 컴포넌트로 분리.
 * CashService는 이 클래스가 아니라 PaymentGatewayClient 인터페이스로 의존하므로,
 * PG 전환 시 이 클래스를 새 PG용 구현체로 교체하기만 하면 됨.
 */
@Component
public class TossApiClient implements PaymentGatewayClient {

    private static final String TOSS_CANCEL_URL = "https://api.tosspayments.com/v1/payments/%s/cancel";

    private final WebClient webClient = WebClient.builder().build();

    @Value("${toss.secret-key}")
    private String secretKey;

    /**
     * 결제 취소(환불) — 카드/가상계좌 등 원 결제수단으로 환불 처리됨
     */
    @Override
    public void cancelPayment(String paymentKey, String cancelReason) {
        String encodedKey = Base64.getEncoder().encodeToString((secretKey + ":").getBytes());
        webClient
                .post()
                .uri(String.format(TOSS_CANCEL_URL, paymentKey))
                .header("Authorization", "Basic " + encodedKey)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("cancelReason", cancelReason))
                .retrieve()
                .bodyToMono(Map.class)
                .block();
    }
}
