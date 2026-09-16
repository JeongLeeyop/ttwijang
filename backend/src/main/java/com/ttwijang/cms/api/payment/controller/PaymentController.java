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
 * manual.inicis.com/pay/pro.html 기준 — 결제창은 SDK가 기기를 판별해 모바일이면 전체 페이지 이동,
 * PC면 iframe 모달로 띄우고, 콜백 응답으로 사용자를 결과 페이지로 되돌려보내는 작은 HTML을 반환함.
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

    /**
     * 결제 용도에 따라 돌아갈 결과 페이지가 다름.
     *
     * 가입비는 2026-09부터 캐시 차감으로 바뀌어 PG를 타지 않으므로, 실제로는 캐시 충전 경로만
     * 남았다. 분기는 TEAM_JOIN_FEE로 생성된 옛 PaymentRequest가 뒤늦게 콜백될 가능성에 대비해 둔다.
     */
    private String resultUrlFor(PaymentRequest request) {
        if (request != null && request.getPurpose() == PaymentRequest.PaymentPurpose.TEAM_JOIN_FEE) {
            return joinFeeResultUrl;
        }
        return frontendResultUrl;
    }

    /**
     * 결제 후 사용자를 결과 페이지로 돌려보내는 HTML.
     *
     * 결제창이 뜨는 방식이 기기에 따라 달라서(SDK가 UA로 판별) 세 경우를 모두 처리해야 함:
     *  - 모바일: 전체 페이지 이동(target=_self) → 이 창 자체를 결과 페이지로 보냄
     *  - PC: 화면 위 모달 안 iframe → **부모창**을 보내야 함. 이걸 빠뜨리면 결과 페이지가
     *        모달 안 작은 iframe에 렌더링됨(콜백 응답도 우리 도메인이라 same-origin이므로 접근 가능)
     *  - 팝업: 이니시스·카드사가 별도 창을 띄운 경우 → opener를 보내고 팝업은 닫음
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
                + "try {"
                + "  if (window.opener && window.opener !== window) { window.opener.location.href = url; window.close(); }"
                + "  else if (window.parent && window.parent !== window) { window.parent.location.href = url; }"
                + "  else { location.href = url; }"
                + "} catch (e) { location.href = url; }"
                + "</script></body></html>";
        return ResponseEntity.ok(html);
    }

    private String URIEncode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
