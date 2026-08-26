package com.ttwijang.cms.api.payment.controller;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import javax.transaction.Transactional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.provider.OAuth2Authentication;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ttwijang.cms.api.payment.repository.PaymentRequestRepository;
import com.ttwijang.cms.api.payment.service.PaymentGatewayService;
import com.ttwijang.cms.entity.PaymentRequest;
import com.ttwijang.cms.oauth.SinghaUser;

import lombok.RequiredArgsConstructor;

/**
 * KG이니시스 INIpay PRO 결제 요청/콜백 처리.
 * manual.inicis.com/pay/pro.html 기준 — 결제창은 팝업으로 뜨므로, 콜백 응답은 리다이렉트가 아니라
 * 팝업을 닫고 opener(원래 탭)를 결과 페이지로 보내는 작은 HTML을 반환함.
 */
@RestController
@RequestMapping("/api/client/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentGatewayService paymentGatewayService;
    private final PaymentRequestRepository paymentRequestRepository;

    @Value("${inicis.mid}")
    private String inicisMid;

    @Value("${inicis.hash-key}")
    private String inicisHashKey;

    @Value("${inicis.callback-url}")
    private String inicisCallbackUrl;

    @Value("${inicis.close-url}")
    private String inicisCloseUrl;

    @Value("${toss.frontend-result-url}")
    private String frontendResultUrl;

    /**
     * 결제 준비 — orderId(P_OID) 생성, PaymentRequest 저장, 결제창 호출에 필요한 파라미터 일체 반환.
     * P_CHKFAKE(위변조 검증 해시)는 hashKey가 노출되면 안 되므로 반드시 서버에서 계산해서 내려줌.
     */
    @PostMapping("/prepare")
    public ResponseEntity<Map<String, Object>> prepare(
            OAuth2Authentication auth,
            @RequestBody Map<String, Object> body) throws Exception {

        SinghaUser user = (SinghaUser) auth.getPrincipal();
        int amount = (int) body.get("amount");
        if (amount < 1000 || amount > 50000) {
            throw new IllegalArgumentException("충전 금액은 1,000원 이상 50,000원 이하만 가능합니다.");
        }
        String orderName = (String) body.getOrDefault("orderName", "캐시 충전");

        String orderId = inicisMid + System.currentTimeMillis();
        String timestamp = String.valueOf(System.currentTimeMillis());

        PaymentRequest req = new PaymentRequest(orderId, orderName, user.getUser().getUid(), amount);
        paymentRequestRepository.save(req);

        String chkfake = generateChkfake(String.valueOf(amount), orderId, timestamp);

        Map<String, Object> result = new HashMap<>();
        result.put("P_MID", inicisMid);
        result.put("P_OID", orderId);
        result.put("P_AMT", String.valueOf(amount));
        result.put("P_GOODS", orderName);
        result.put("P_TIMESTAMP", timestamp);
        result.put("P_CHKFAKE", chkfake);
        result.put("P_NEXT_URL", inicisCallbackUrl);
        result.put("P_NOTI_URL", inicisCallbackUrl);
        result.put("P_CLOSE_URL", inicisCloseUrl);
        return ResponseEntity.ok(result);
    }

    /** P_CHKFAKE = BASE64(SHA512(P_AMT + P_OID + P_TIMESTAMP + HashKey)) — 문서 예시값으로 검증됨 */
    private String generateChkfake(String amt, String oid, String timestamp) throws Exception {
        String input = amt + oid + timestamp + inicisHashKey;
        MessageDigest md = MessageDigest.getInstance("SHA-512");
        byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(digest);
    }

    /**
     * 이니시스 결제 인증 콜백 (P_NEXT_URL / P_NOTI_URL) — 결제 팝업이 이 URL로 POST함.
     */
    @PostMapping(value = "/inicis/callback", produces = MediaType.TEXT_HTML_VALUE)
    @Transactional
    public ResponseEntity<String> inicisCallback(@RequestParam Map<String, String> params) {
        String orderId = params.get("P_OID");
        String amount = params.get("P_AMT");

        PaymentRequest existing = paymentRequestRepository.findByOrderId(orderId).orElse(null);
        if (existing != null && existing.getStatus() == 1) {
            return closePopupHtml(true, amount, null);
        }

        try {
            paymentGatewayService.confirmPayment(params);
            return closePopupHtml(true, amount, null);
        } catch (Exception e) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            String message = e.getMessage() != null ? e.getMessage() : "결제 처리 중 오류가 발생했습니다.";
            return closePopupHtml(false, amount, message);
        }
    }

    /**
     * 결제 팝업을 닫고, 원래 탭(opener)을 결과 페이지로 이동시키는 HTML.
     * opener가 없으면(팝업이 아니라 직접 접근한 경우) 이 창 자체를 이동시킴.
     */
    private ResponseEntity<String> closePopupHtml(boolean success, String amount, String message) {
        StringBuilder resultUrl = new StringBuilder(frontendResultUrl)
                .append("?success=").append(success)
                .append("&amount=").append(URIEncode(amount == null ? "0" : amount));
        if (message != null) {
            resultUrl.append("&message=").append(URIEncode(message));
        }

        String html = "<!DOCTYPE html><html><body><script>"
                + "var url = '" + resultUrl + "';"
                + "if (window.opener) { window.opener.location.href = url; window.close(); }"
                + "else { location.href = url; }"
                + "</script></body></html>";
        return ResponseEntity.ok(html);
    }

    private String URIEncode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
