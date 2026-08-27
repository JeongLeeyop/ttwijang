package com.ttwijang.cms.api.payment.controller;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import javax.transaction.Transactional;

import org.springframework.beans.factory.annotation.Value;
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
import com.ttwijang.cms.api.payment.service.InicisCheckoutService;
import com.ttwijang.cms.api.payment.service.PaymentGatewayService;
import com.ttwijang.cms.entity.PaymentRequest;
import com.ttwijang.cms.oauth.SinghaUser;

import lombok.RequiredArgsConstructor;

/**
 * KG이니시스 INIpay PRO 결제 요청/콜백 처리.
 * manual.inicis.com/pay/pro.html 기준 — 결제창은 P_DEVICE_TYPE=MOBILE로 요청해 전체 페이지 이동
 * 방식으로 띄우고, 콜백 응답으로 사용자를 결과 페이지로 되돌려보내는 작은 HTML을 반환함.
 *
 * 캐시 충전과 팀 가입비가 같은 결제창/콜백을 공유하며, PaymentRequest.purpose로 분기됨.
 */
@RestController
@RequestMapping("/api/client/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentGatewayService paymentGatewayService;
    private final PaymentRequestRepository paymentRequestRepository;
    private final InicisCheckoutService inicisCheckoutService;

    @Value("${toss.frontend-result-url}")
    private String frontendResultUrl;

    @Value("${inicis.join-fee-result-url}")
    private String joinFeeResultUrl;

    /**
     * 캐시 충전 결제 준비 — orderId(P_OID) 생성, PaymentRequest 저장, 결제창 호출 파라미터 일체 반환.
     * 팀 가입비 결제는 /api/team-fee/join-fee/prepare 를 사용(금액을 서버에서 확정해야 하므로 별도).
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

        return ResponseEntity.ok(inicisCheckoutService.prepare(
                orderName, amount, user.getUser().getUid(),
                PaymentRequest.PaymentPurpose.CASH_CHARGE, null));
    }

    /**
     * 이니시스 결제 인증 콜백 (P_NEXT_URL / P_NOTI_URL) — 결제창이 이 URL로 POST함.
     */
    @PostMapping(value = "/inicis/callback", produces = MediaType.TEXT_HTML_VALUE)
    @Transactional
    public ResponseEntity<String> inicisCallback(@RequestParam Map<String, String> params) {
        String orderId = params.get("P_OID");
        String amount = params.get("P_AMT");

        PaymentRequest existing = paymentRequestRepository.findByOrderId(orderId).orElse(null);
        String resultUrl = resultUrlFor(existing);

        if (existing != null && existing.getStatus() == 1) {
            return paymentResultHtml(resultUrl, true, amount, null);
        }

        try {
            paymentGatewayService.confirmPayment(params);
            return paymentResultHtml(resultUrl, true, amount, null);
        } catch (Exception e) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            String message = e.getMessage() != null ? e.getMessage() : "결제 처리 중 오류가 발생했습니다.";
            return paymentResultHtml(resultUrl, false, amount, message);
        }
    }

    /** 결제 용도에 따라 돌아갈 결과 페이지가 다름 */
    private String resultUrlFor(PaymentRequest request) {
        if (request != null && request.getPurpose() == PaymentRequest.PaymentPurpose.TEAM_JOIN_FEE) {
            return joinFeeResultUrl;
        }
        return frontendResultUrl;
    }

    /**
     * 결제 후 사용자를 결과 페이지로 돌려보내는 HTML.
     *
     * 결제창은 P_DEVICE_TYPE=MOBILE로 요청해서 전체 페이지 이동(target=_self)으로 뜨므로 —
     * 480px 고정폭 레이아웃에서 SDK의 iframe 모달이 화면에 안 맞았던 문제 때문(cashCharge.vue 주석
     * 참고) — 보통은 opener가 없어서 `location.href` 분기를 탐. opener 분기는 이니시스나 카드사
     * 쪽에서 별도 창을 띄운 예외적인 경우를 위한 안전장치로 남겨둠.
     */
    private ResponseEntity<String> paymentResultHtml(String baseUrl, boolean success, String amount, String message) {
        StringBuilder resultUrl = new StringBuilder(baseUrl)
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
