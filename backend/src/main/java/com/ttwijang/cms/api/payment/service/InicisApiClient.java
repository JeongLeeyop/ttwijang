package com.ttwijang.cms.api.payment.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import lombok.extern.slf4j.Slf4j;

/**
 * KG이니시스 결제 취소(환불) — manual.inicis.com/pay/cancel.html (iniapi V1) 기준.
 * hashData = HEX(SHA512(INIAPIKey + type + paymethod + timestamp + clientIp + mid + tid))
 * KG이니시스 문서의 실제 예제값(popup_21)으로 이 공식을 직접 계산해 일치를 확인했음(2026-08).
 *
 * inicis.api-key(INIAPI Key)는 signKey/HashKey와 다른 별도 값 — 가맹점관리자 ▶ 상점정보 ▶
 * 계약정보 ▶ KEY 정보 화면에서 별도로 확인 필요. 값이 비어 있으면 취소 호출 시 실패함.
 */
@Slf4j
@Component
public class InicisApiClient implements PaymentGatewayClient {

    private static final String REFUND_URL = "https://iniapi.inicis.com/api/v1/refund";
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final WebClient webClient = WebClient.builder().build();

    @Value("${inicis.mid}")
    private String mid;

    @Value("${inicis.api-key}")
    private String apiKey;

    @Value("${inicis.client-ip}")
    private String clientIp;

    @Override
    public void cancelPayment(String paymentKey, String cancelReason) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("이니시스 INIAPI Key(inicis.api-key)가 설정되지 않아 환불을 처리할 수 없습니다.");
        }

        String type = "Refund";
        String paymethod = "Card"; // 카드 결제만 사용하므로 고정
        String timestamp = LocalDateTime.now().format(TIMESTAMP_FORMAT);
        String tid = paymentKey;

        String hashData = generateHashData(apiKey, type, paymethod, timestamp, clientIp, mid, tid);

        Map<String, String> params = new LinkedHashMap<>();
        params.put("type", type);
        params.put("paymethod", paymethod);
        params.put("timestamp", timestamp);
        params.put("clientIp", clientIp);
        params.put("mid", mid);
        params.put("tid", tid);
        params.put("msg", cancelReason);
        params.put("hashData", hashData);

        Map<String, Object> response;
        try {
            response = webClient.post()
                    .uri(REFUND_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .bodyValue(toFormUrlEncoded(params))
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(java.time.Duration.ofSeconds(30));
        } catch (RuntimeException e) {
            // 타임아웃·연결 끊김 — 이니시스에서 취소가 됐는지 모른다. 우리는 실패로 처리(캐시 유지)하므로, 실제로 취소됐다면
            // 카드 환불 + 캐시 잔존이 된다. 다시 환불을 누르면 이니시스가 "이미 취소"로 거절해 자동 정리되지 않으니 수동 대사 필요.
            log.error("[Inicis] ⚠️ 환불 결과 불명 — 이니시스 관리자에서 tid 취소 여부 확인 필요. tid={}, error={}", tid, e.getMessage(), e);
            throw new IllegalStateException("이니시스 환불 응답을 받지 못했습니다: " + e.getMessage(), e);
        }

        String resultCode = response != null ? String.valueOf(response.get("resultCode")) : null;
        if (!"00".equals(resultCode)) {
            String resultMsg = response != null ? String.valueOf(response.get("resultMsg")) : "응답 없음";
            throw new IllegalStateException("이니시스 환불 실패: " + resultMsg);
        }
    }

    private String generateHashData(String... parts) {
        try {
            StringBuilder plain = new StringBuilder();
            for (String part : parts) {
                plain.append(part);
            }
            MessageDigest md = MessageDigest.getInstance("SHA-512");
            byte[] digest = md.digest(plain.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("해시 생성 실패", e);
        }
    }

    private String toFormUrlEncoded(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        params.forEach((key, value) -> {
            if (sb.length() > 0) sb.append("&");
            sb.append(key).append("=").append(URLEncoder.encode(value, StandardCharsets.UTF_8));
        });
        return sb.toString();
    }
}
