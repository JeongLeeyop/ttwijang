package com.ttwijang.cms.api.payment.service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import com.ttwijang.cms.api.cash.dto.CashDto;
import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.payment.repository.PaymentRequestRepository;
import com.ttwijang.cms.api.teamfee.service.TeamJoinFeeService;
import com.ttwijang.cms.entity.PaymentRequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * KG이니시스 INIpay PRO 결제 승인 처리.
 * manual.inicis.com/pay/pro.html 문서 + 공식 JSP 샘플(demo/JSP/1. 결제인증, 승인) 기준으로 구현,
 * 문서의 실제 예시값으로 해시 공식을 직접 검증함(2026-08).
 */
@Slf4j
@Service
@RequiredArgsConstructor
class InicisPaymentServiceImpl implements PaymentGatewayService {

    private static final String APPROVAL_URL_TEMPLATE = "https://%spaypro.inicis.com/payment/v1/rest/payAppl.ini";

    private final WebClient webClient = WebClient.builder().build();
    private final PaymentRequestRepository paymentRequestRepository;
    private final CashService cashService;
    private final TeamJoinFeeService teamJoinFeeService;

    @Override
    public void confirmPayment(Map<String, String> callbackParams) throws Exception {
        String status = callbackParams.get("P_STATUS");
        if (!"00".equals(status)) {
            throw new IllegalArgumentException(callbackParams.getOrDefault("P_RMESG", "결제 인증에 실패했습니다."));
        }

        String oid = callbackParams.get("P_OID");
        PaymentRequest paymentRequest = paymentRequestRepository.findByOrderId(oid)
                .orElseThrow(() -> new IllegalArgumentException("유효하지 않은 주문번호입니다."));

        // 콜백 중복 도착 방어 — 컨트롤러에서도 확인하지만 경쟁 상태 방지를 위해 서비스에서도 재확인
        if (paymentRequest.getStatus() == 1) {
            return;
        }

        int amount = Integer.parseInt(callbackParams.get("P_AMT"));
        if (paymentRequest.getAmount() != amount) {
            throw new IllegalArgumentException("결제 금액이 일치하지 않습니다.");
        }

        Map<String, String> applResult = requestApproval(callbackParams);
        if (!"00".equals(applResult.get("P_STATUS"))) {
            throw new IllegalArgumentException("결제 승인에 실패했습니다: " + applResult.get("P_RMESG"));
        }

        paymentRequest.setStatus(1);
        paymentRequestRepository.save(paymentRequest);

        // 승인거래번호(P_APPL_TID) — 환불 시 tid로 재사용됨
        String tid = applResult.get("P_APPL_TID");

        if (paymentRequest.getPurpose() == PaymentRequest.PaymentPurpose.TEAM_JOIN_FEE) {
            teamJoinFeeService.completeJoinFeePayment(paymentRequest, tid);
            return;
        }

        CashDto.ChargeRequest chargeRequest = CashDto.ChargeRequest.builder()
                .amount(amount)
                .paymentMethod("CARD")
                .paymentReferenceId(tid)
                .build();
        cashService.charge(chargeRequest, paymentRequest.getUserUid());
    }

    /**
     * STEP 3: 승인요청 — https://{P_IDCNAME}paypro.inicis.com/payment/v1/rest/payAppl.ini
     * 콜백으로 받은 P_IDCNAME(IDC 센터코드)로 요청 대상 서버가 결정됨.
     */
    private Map<String, String> requestApproval(Map<String, String> callbackParams) {
        String applUrl = String.format(APPROVAL_URL_TEMPLATE, callbackParams.get("P_IDCNAME"));
        String requestBody = "P_MID=" + callbackParams.get("P_MID")
                + "&P_AUTH_TID=" + callbackParams.get("P_AUTH_TID")
                + "&P_AMT=" + callbackParams.get("P_AMT")
                + "&P_CHARSET=UTF-8";

        String responseBody = webClient.post()
                .uri(applUrl)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        return parseNvp(responseBody);
    }

    /** 승인 응답은 JSON이 아니라 "key=value&key=value" 형식(NVP) — 공식 샘플과 동일하게 파싱 */
    private Map<String, String> parseNvp(String body) {
        Map<String, String> result = new HashMap<>();
        if (body == null || body.isBlank()) return result;
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                result.put(kv[0], kv[1]);
            }
        }
        return result;
    }
}
