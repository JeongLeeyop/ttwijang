package com.ttwijang.cms.api.payment.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import javax.persistence.EntityManager;
import javax.persistence.LockModeType;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import com.ttwijang.cms.api.cash.dto.CashDto;
import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.payment.repository.PaymentRequestRepository;
import com.ttwijang.cms.entity.PaymentRequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * KG이니시스 INIpay PRO 결제 승인 처리.
 * manual.inicis.com/pay/pro.html 문서 + 공식 JSP 샘플(demo/JSP/1. 결제인증, 승인) 기준으로 구현,
 * 문서의 실제 예시값으로 해시 공식을 직접 검증함(2026-08).
 *
 * ⚠️ 콜백(P_NEXT_URL)은 사용자 브라우저가 보내는 POST라 **모든 값이 위조 가능**하다(2026-11-30 보강).
 *  - 승인 서버 호스트를 만드는 P_IDCNAME은 문서의 값(fc/ks/stg)만 허용 — 예전엔 그대로 끼워 넣어서
 *    "evil.com/x?" 같은 값으로 승인 요청을 공격자 서버로 보내고 가짜 성공 응답으로 무료 충전이 가능했다.
 *  - 승인 요청의 P_MID·P_AMT는 콜백 값이 아니라 서버 설정값·PaymentRequest 금액을 쓴다.
 *  - 승인 응답의 P_OID·P_AMT·P_MID가 우리 주문과 일치하고 P_APPL_TID가 있어야 충전한다.
 *  - 승인 후 검증 실패·충전 실패 시 망취소(payNetCancel.ini)로 승인을 되돌린다(승인TID 기준 1분 이내).
 */
@Slf4j
@Service
@RequiredArgsConstructor
class InicisPaymentServiceImpl implements PaymentGatewayService {

    private static final String APPROVAL_URL_TEMPLATE = "https://%spaypro.inicis.com/payment/v1/rest/payAppl.ini";
    private static final String NET_CANCEL_URL_TEMPLATE = "https://%spaypro.inicis.com/payment/v1/rest/payNetCancel.ini";
    /** 문서 STEP 2 인증결과: "IDC센터코드 [ fc, ks, stg ]" */
    /** 이 WebClient엔 타임아웃 설정이 없다 — 없으면 이니시스가 응답을 안 줄 때 주문 행 잠금을 쥔 채 무기한 대기한다 */
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(30);
    private static final Set<String> ALLOWED_IDC = Set.of("fc", "ks", "stg");

    private final WebClient webClient = WebClient.builder().build();
    private final PaymentRequestRepository paymentRequestRepository;
    private final CashService cashService;
    private final EntityManager entityManager;

    @Value("${inicis.mid}")
    private String inicisMid;

    @Value("${inicis.hash-key}")
    private String inicisHashKey;

    /** 호출부(PaymentController.inicisCallback)의 트랜잭션 안에서 실행된다 — 예외 시 DB는 전부 롤백. */
    @Override
    public void confirmPayment(Map<String, String> callbackParams) throws Exception {
        String status = callbackParams.get("P_STATUS");
        if (!"00".equals(status)) {
            throw new IllegalArgumentException(callbackParams.getOrDefault("P_RMESG", "결제 인증에 실패했습니다."));
        }

        String oid = callbackParams.get("P_OID");
        // 같은 주문 콜백이 동시에 와도 하나씩 처리 — 뒤 요청은 status=1을 보고 끝난다
        PaymentRequest paymentRequest = paymentRequestRepository.findByOrderIdForUpdate(oid)
                .orElseThrow(() -> new IllegalArgumentException("유효하지 않은 주문번호입니다."));
        // 호출부(PaymentController)가 같은 트랜잭션에서 이 주문을 먼저 읽어 둔다 — 그러면 Hibernate는 잠금 쿼리 결과로
        // 상태를 갱신하지 않고 그 옛 객체를 돌려줘, 동시 콜백 두 번째 요청도 status=0을 보고 또 승인·충전한다. 잠금 모드로 다시 읽는다.
        entityManager.refresh(paymentRequest, LockModeType.PESSIMISTIC_WRITE);
        if (paymentRequest.getStatus() == 1) {
            return;
        }

        int amount;
        try {
            amount = Integer.parseInt(callbackParams.get("P_AMT"));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("결제 금액이 올바르지 않습니다.");
        }
        if (paymentRequest.getAmount() != amount) {
            throw new IllegalArgumentException("결제 금액이 일치하지 않습니다.");
        }

        String idc = callbackParams.get("P_IDCNAME");
        if (idc == null || !ALLOWED_IDC.contains(idc)) {
            log.error("[Payment] 허용되지 않은 P_IDCNAME — oid={}, idc={}", oid, idc);
            throw new IllegalArgumentException("유효하지 않은 결제 응답입니다.");
        }
        String authTid = callbackParams.get("P_AUTH_TID");
        if (authTid == null || authTid.isBlank()) {
            throw new IllegalArgumentException("유효하지 않은 결제 응답입니다.");
        }

        Map<String, String> applResult;
        try {
            applResult = requestApproval(idc, authTid, paymentRequest.getAmount());
        } catch (RuntimeException e) {
            // 타임아웃·연결 끊김이면 이니시스에선 승인됐을 수 있다 — 문서상 망취소는 바로 이런 경우(인증TID 기준 10분 이내)를 위한 것
            log.error("[Payment] 승인 요청 응답 불명 → 망취소 시도 — oid={}, error={}", oid, e.getMessage(), e);
            netCancel(idc, authTid, paymentRequest, "승인 응답 수신 실패");
            throw new IllegalArgumentException("결제 승인 응답을 받지 못해 결제를 취소했습니다. 다시 시도해주세요.");
        }
        if (!"00".equals(applResult.get("P_STATUS"))) {
            throw new IllegalArgumentException("결제 승인에 실패했습니다: " + applResult.get("P_RMESG"));
        }

        // ── 여기부터는 이니시스 승인 완료 상태 — 실패하면 반드시 망취소해야 카드 결제만 남는 일이 없다 ──
        String tid = applResult.get("P_APPL_TID");
        try {
            verifyApproval(applResult, paymentRequest, tid);

            paymentRequest.setStatus(1);
            paymentRequestRepository.saveAndFlush(paymentRequest);

            // 가입비는 2026-09부터 캐시 차감으로 바뀌어 이 경로로 오지 않음(teamfee/CLAUDE.md 참고).
            // PG를 타는 결제는 이제 캐시 충전뿐이다.
            CashDto.ChargeRequest chargeRequest = CashDto.ChargeRequest.builder()
                    .amount(paymentRequest.getAmount())
                    .paymentMethod("CARD")
                    .paymentReferenceId(tid)
                    .build();
            cashService.charge(chargeRequest, paymentRequest.getUserUid());
        } catch (RuntimeException e) {
            log.error("[Payment] 승인 후 처리 실패 → 망취소 시도 — oid={}, tid={}, error={}", oid, tid, e.getMessage(), e);
            netCancel(idc, authTid, paymentRequest, e.getMessage());
            throw new IllegalArgumentException("결제 처리 중 오류가 발생해 결제를 취소했습니다. 다시 시도해주세요.");
        }
    }

    /**
     * 승인 응답이 우리 주문 건에 대한 것인지 — 값이 있는데 어긋나면 충전하지 않는다.
     * 호스트가 이니시스 도메인으로 고정돼 있어 응답 위조는 막혀 있고, 이건 보조 방어다. 결제수단에 따라 일부 필드가
     * 빠질 가능성 때문에(문서: "응답파라미터는 추후 요건에 의해 임의로 추가될 수 있습니다") 없으면 경고만 남긴다 —
     * 없다고 실패 처리하면 정상 결제가 전부 망취소된다. 승인거래번호는 환불에 꼭 필요하므로 필수.
     */
    private void verifyApproval(Map<String, String> appl, PaymentRequest request, String tid) {
        if (tid == null || tid.isBlank()) {
            throw new IllegalStateException("승인 응답에 승인거래번호(P_APPL_TID)가 없습니다.");
        }
        checkField(appl, "P_OID", request.getOrderId(), request);
        checkField(appl, "P_AMT", String.valueOf(request.getAmount()), request);
        checkField(appl, "P_MID", inicisMid, request);
        // 결제창 결제수단(P_PAY_TYPE=CARD)은 브라우저가 보내는 값이라 바꿀 수 있다. 가상계좌는 승인(=계좌 발급) 시점에
        // 입금 전이라, 이걸 충전으로 처리하면 돈 없이 캐시가 생긴다 — 입금통보(P_NOTI_URL) 처리는 구현돼 있지 않음.
        String payType = appl.get("P_TYPE");
        if (payType != null && "VBANK".equalsIgnoreCase(payType.trim())) {
            throw new IllegalStateException("가상계좌 결제는 지원하지 않습니다.");
        }
    }

    private static void checkField(Map<String, String> appl, String key, String expected, PaymentRequest request) {
        String actual = appl.get(key);
        if (actual == null || actual.isBlank()) {
            log.warn("[Payment] 승인 응답에 {} 없음 — 대조 생략. oid={}", key, request.getOrderId());
            return;
        }
        if (!expected.equals(actual.trim())) {
            throw new IllegalStateException("승인 응답 " + key + " 불일치: " + actual);
        }
    }

    /**
     * STEP 3: 승인요청 — https://{P_IDCNAME}paypro.inicis.com/payment/v1/rest/payAppl.ini
     * P_IDCNAME은 호출 전에 허용 목록으로 검증된 값만 들어온다.
     */
    private Map<String, String> requestApproval(String idc, String authTid, int amount) {
        String applUrl = String.format(APPROVAL_URL_TEMPLATE, idc);
        String requestBody = "P_MID=" + enc(inicisMid)
                + "&P_AUTH_TID=" + enc(authTid)
                + "&P_AMT=" + amount
                + "&P_CHARSET=UTF-8";

        String responseBody = webClient.post()
                .uri(applUrl)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .block(HTTP_TIMEOUT);

        return parseNvp(responseBody);
    }

    /**
     * (예외) 망취소 — 승인 후 가맹점 처리 중 예외 시. 문서: 인증TID 기준 10분, 승인TID 기준 1분 이내.
     * P_CHKFAKE = BASE64(SHA512(P_AMT + P_OID + P_TIMESTAMP + HashKey)) — 결제 요청과 같은 공식.
     * 망취소마저 실패하면 승인만 남은 상태라 관리자가 이니시스 관리자에서 직접 취소해야 한다(ERROR 로그로 남김).
     */
    private void netCancel(String idc, String authTid, PaymentRequest request, String reason) {
        try {
            String amt = String.valueOf(request.getAmount());
            String timestamp = String.valueOf(System.currentTimeMillis());
            String chkfake = sha512Base64(amt + request.getOrderId() + timestamp + inicisHashKey);
            String msg = reason == null ? "가맹점 처리 오류" : reason;
            if (msg.length() > 40) msg = msg.substring(0, 40);

            String body = "P_MID=" + enc(inicisMid)
                    + "&P_AUTH_TID=" + enc(authTid)
                    + "&P_AMT=" + amt
                    + "&P_OID=" + enc(request.getOrderId())
                    + "&P_CANCEL_MSG=" + enc(msg)
                    + "&P_TIMESTAMP=" + timestamp
                    + "&P_CHKFAKE=" + enc(chkfake)
                    + "&P_CHARSET=UTF-8";

            String responseBody = webClient.post()
                    .uri(String.format(NET_CANCEL_URL_TEMPLATE, idc))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(HTTP_TIMEOUT);
            Map<String, String> res = parseNvp(responseBody);
            if ("00".equals(res.get("P_STATUS"))) {
                log.warn("[Payment] 망취소 완료 — oid={}, tid={}", request.getOrderId(), res.get("P_APPL_TID"));
            } else {
                log.error("[Payment] 망취소 실패 — 이니시스 관리자에서 수동 취소 필요. oid={}, authTid={}, status={}, msg={}",
                        request.getOrderId(), authTid, res.get("P_STATUS"), res.get("P_RMESG"));
            }
        } catch (Exception e) {
            log.error("[Payment] 망취소 호출 오류 — 이니시스 관리자에서 수동 취소 필요. oid={}, authTid={}, error={}",
                    request.getOrderId(), authTid, e.getMessage(), e);
        }
    }

    private static String sha512Base64(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-512");
        return Base64.getEncoder().encodeToString(md.digest(input.getBytes(StandardCharsets.UTF_8)));
    }

    private static String enc(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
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
