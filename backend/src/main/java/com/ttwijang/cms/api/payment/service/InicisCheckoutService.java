package com.ttwijang.cms.api.payment.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.payment.repository.PaymentRequestRepository;
import com.ttwijang.cms.entity.PaymentRequest;

import lombok.RequiredArgsConstructor;

/**
 * KG이니시스 INIpay PRO 결제창 호출에 필요한 파라미터 생성 공용 서비스.
 * 캐시 충전과 팀 가입비 결제가 같은 결제창/승인 흐름을 쓰므로 여기로 모음.
 *
 * 금액은 반드시 호출하는 서비스가 서버에서 확정한 값을 넘겨야 함(클라이언트가 보낸 금액을 그대로
 * 쓰면 위변조 가능) — P_CHKFAKE도 이 금액 기준으로 계산되고 승인 시 재검증됨.
 */
@Service
@RequiredArgsConstructor
public class InicisCheckoutService {

    private final PaymentRequestRepository paymentRequestRepository;

    @Value("${inicis.mid}")
    private String inicisMid;

    @Value("${inicis.hash-key}")
    private String inicisHashKey;

    @Value("${inicis.callback-url}")
    private String inicisCallbackUrl;

    @Value("${inicis.close-url}")
    private String inicisCloseUrl;

    @Transactional
    public Map<String, Object> prepare(String orderName, int amount, String userUid,
            PaymentRequest.PaymentPurpose purpose, String referenceUid) throws Exception {
        // 밀리초만 쓰면 같은 순간 두 요청의 주문번호가 겹친다(order_id 유니크 제약 없음 → 콜백에서 조회 실패) — 난수를 덧붙인다
        String orderId = inicisMid + System.currentTimeMillis()
                + String.format("%04d", java.util.concurrent.ThreadLocalRandom.current().nextInt(10000));
        String timestamp = String.valueOf(System.currentTimeMillis());

        paymentRequestRepository.save(
                new PaymentRequest(orderId, orderName, userUid, amount, purpose, referenceUid));

        Map<String, Object> result = new HashMap<>();
        result.put("P_MID", inicisMid);
        result.put("P_OID", orderId);
        result.put("P_AMT", String.valueOf(amount));
        result.put("P_GOODS", orderName);
        result.put("P_TIMESTAMP", timestamp);
        result.put("P_CHKFAKE", generateChkfake(String.valueOf(amount), orderId, timestamp));
        result.put("P_NEXT_URL", inicisCallbackUrl);
        result.put("P_NOTI_URL", inicisCallbackUrl);
        result.put("P_CLOSE_URL", inicisCloseUrl);
        return result;
    }

    /** P_CHKFAKE = BASE64(SHA512(P_AMT + P_OID + P_TIMESTAMP + HashKey)) — 문서 예시값으로 검증됨 */
    private String generateChkfake(String amt, String oid, String timestamp) throws Exception {
        String input = amt + oid + timestamp + inicisHashKey;
        MessageDigest md = MessageDigest.getInstance("SHA-512");
        byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(digest);
    }
}
