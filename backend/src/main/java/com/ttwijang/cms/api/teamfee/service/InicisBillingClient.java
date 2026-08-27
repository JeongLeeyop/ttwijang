package com.ttwijang.cms.api.teamfee.service;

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

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * KG이니시스 "이니라이트페이" 빌링(정기과금) 모듈 — manual.inicis.com/pay/bill.html,
 * 공식 데모(demo/정기결제/INIbill_mo_req_new.jsp, INIbill_mo_return_new.jsp)로 필드/흐름 검증.
 * PRO 모듈(캐시충전)과 완전히 별개 모듈이며 키 체계도 다름 — INILite Key는 signKey/모바일 hashkey/
 * INIAPI Key 어느 것과도 다른 별도 값(가맹점관리자 ▶ 상점정보 ▶ 계약정보 ▶ KEY 정보 ▶ "INILite/Express Key").
 *
 * ⚠️ 검증되지 않은 부분(문서/데모 어디에도 명시 안 됨, 실거래 테스트로 확인 필요):
 * - 빌키발급 요청 hashData의 출력 인코딩(hex/base64) — 여기서는 INIAPI 계열(환불 등)과 동일하게 hex로 구현.
 * - 정기청구 API hashData의 "data" 부분 — JSON 직렬화 방식(필드 순서/공백)이 정확히 무엇을 기대하는지 미확인.
 *   여기서는 문서 파라미터 표 순서(url,moid,goodName,buyerName,buyerEmail,buyerTel,price,billKey,authentification)대로
 *   Jackson 기본 직렬화(공백 없는 compact JSON)를 사용.
 * 두 값 모두 이니시스 테스트 MID(INIBillTst)로 실거래 테스트해서 확인 필요.
 */
@Slf4j
@Component
public class InicisBillingClient {

    private static final String BILLKEY_ISSUE_URL = "https://inilitepay.inicis.com/pay/card/billing";
    private static final String BILLING_CHARGE_URL = "https://iniapi.inicis.com/v2/pg/billing";
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final WebClient webClient = WebClient.builder().build();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${inicis.mid}")
    private String mid;

    @Value("${inicis.api-key}")
    private String apiKey;

    @Value("${inicis.client-ip}")
    private String clientIp;

    @Value("${inicis.inilite-key}")
    private String iniliteKey;

    public String getMid() {
        return mid;
    }

    public String getBillkeyIssueUrl() {
        return BILLKEY_ISSUE_URL;
    }

    public String nowTimestamp() {
        return LocalDateTime.now().format(TIMESTAMP_FORMAT);
    }

    /** 빌키 발급 요청 hashData = SHA512(price + mid + orderId + timestamp + INILitekey) — 문서 표기 그대로 */
    public String generateBillKeyRequestHash(String price, String orderId, String timestamp) {
        if (iniliteKey == null || iniliteKey.isBlank()) {
            throw new IllegalStateException("이니시스 INILite Key(inicis.inilite-key)가 설정되지 않았습니다.");
        }
        String input = price + mid + orderId + timestamp + iniliteKey;
        return sha512Hex(input);
    }

    /**
     * 정기 청구(빌링승인) — 발급된 billKey로 실제 결제 실행.
     * hashData = SHA512(INIAPIKey + mid + type + timestamp + data), data는 JSON 직렬화 문자열.
     *
     * @return 이니시스 tid (승인 성공 시)
     */
    public String chargeBillingKey(String billKey, String moid, int amount,
            String buyerName, String buyerEmail, String buyerTel, String goodName) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("이니시스 INIAPI Key(inicis.api-key)가 설정되지 않아 정기결제를 청구할 수 없습니다.");
        }

        String timestamp = nowTimestamp();
        String type = "billing";

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("url", "https://ttwijang.kr");
        data.put("moid", moid);
        data.put("goodName", goodName);
        data.put("buyerName", buyerName);
        data.put("buyerEmail", buyerEmail);
        data.put("buyerTel", buyerTel);
        data.put("price", String.valueOf(amount));
        data.put("billKey", billKey);
        data.put("authentification", "00");

        String dataJson;
        try {
            dataJson = objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            throw new IllegalStateException("정기결제 요청 데이터 직렬화 실패", e);
        }

        String hashData = sha512Hex(apiKey + mid + type + timestamp + dataJson);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mid", mid);
        body.put("type", type);
        body.put("paymethod", "card");
        body.put("timestamp", timestamp);
        body.put("clientIp", clientIp);
        body.put("hashData", hashData);
        body.put("data", data);

        Map<?, ?> response = webClient.post()
                .uri(BILLING_CHARGE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Map.class)
                .block();

        String resultCode = response != null ? String.valueOf(response.get("resultCode")) : null;
        if (!"00".equals(resultCode) && !"0000".equals(resultCode) && !"SUCCESS".equalsIgnoreCase(resultCode)) {
            String resultMsg = response != null ? String.valueOf(response.get("resultMsg")) : "응답 없음";
            throw new IllegalStateException("이니시스 정기결제 청구 실패: " + resultMsg);
        }

        Object tid = response.get("tid");
        return tid != null ? String.valueOf(tid) : null;
    }

    /**
     * TODO(블로커): 빌키 발급 응답의 billkey는 AES256 암호화 + URL 인코딩된 값이라 그대로 저장하면 안 되고
     * 복호화해서 저장해야 함. manual.inicis.com/pay/bill.html의 "복호화샘플" 다운로드 파일을 받아
     * 정확한 키/IV/모드(CBC 등)를 확인한 뒤 구현할 것 — 지금은 잘못된 값으로 저장해 이후 청구가 전부
     * 실패하는 것을 막기 위해 일부러 예외를 던짐.
     */
    public String decryptBillKey(String encryptedBillKey) {
        throw new UnsupportedOperationException(
                "빌키 복호화 미구현 — manual.inicis.com/pay/bill.html의 복호화샘플 확보 후 구현 필요 (InicisBillingClient.decryptBillKey 참고)");
    }

    private String sha512Hex(String plain) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-512");
            byte[] digest = md.digest(plain.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("해시 생성 실패", e);
        }
    }
}
