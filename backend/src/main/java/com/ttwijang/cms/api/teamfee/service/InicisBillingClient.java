package com.ttwijang.cms.api.teamfee.service;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.annotation.PostConstruct;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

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
 * 빌키발급 요청 hashData는 hex가 맞음(2026-09 실측 확정) — 데모의 SignatureUtil.hash()도 hex를 반환하고,
 * 실계약 MID로 직접 POST해서 resultCode=SUCCESS / orderType=BILLKEY_ISSUANCE 응답을 확인함.
 */
@Slf4j
@Component
public class InicisBillingClient {

    private static final String BILLKEY_ISSUE_URL = "https://inilitepay.inicis.com/pay/card/billing";
    private static final String BILLING_CHARGE_URL = "https://iniapi.inicis.com/v2/pg/billing";
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final WebClient webClient = WebClient.builder().build();
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 테스트 모드 — 이니시스 빌링 테스트 MID(INIBillTst)로 동작.
     *
     * 이니시스 안내(2026-09): "테스트결제창으로도 심사는 가능, 실결제는 심사완료 후 사용가능".
     * 즉 카드심사가 끝나기 전에는 실계약 MID로 실제 결제를 태울 수 없으므로 심사 기간에는 켜둔다.
     * 테스트 MID 거래는 실승인되지만 당일 자정에 자동 취소되므로 실제 청구로 남지 않는다.
     * 심사 완료 후 inicis.billing-test-mode를 false로 바꾸기만 하면 실계약 MID로 전환된다.
     */
    @Value("${inicis.billing-test-mode:false}")
    private boolean testMode;

    // ⚠️ 정기결제는 일반결제(PRO)와 **MID부터 키 세트까지 전부 별개**로 발급됨(2026-09).
    // 일반결제용 inicis.mid / api-key / hash-key를 여기에 쓰면 안 됨 — 값이 서로 다름.
    @Value("${inicis.billing-mid}")
    private String realMid;

    @Value("${inicis.billing-api-key}")
    private String realApiKey;

    @Value("${inicis.inilite-key}")
    private String realIniliteKey;

    @Value("${inicis.billing-test-mid}")
    private String testMid;

    @Value("${inicis.billing-test-api-key}")
    private String testApiKey;

    @Value("${inicis.billing-test-inilite-key}")
    private String testIniliteKey;

    @Value("${inicis.client-ip}")
    private String clientIp;

    @PostConstruct
    void logMode() {
        if (testMode) {
            log.warn("[TeamFee] 정기결제가 **테스트 모드**로 동작합니다 (MID={}). "
                    + "실결제가 발생하지 않으며 테스트 거래는 당일 자정에 자동 취소됩니다. "
                    + "카드심사 완료 후 inicis.billing-test-mode=false로 전환할 것.", testMid);
        } else {
            log.info("[TeamFee] 정기결제 실계약 모드 (MID={})", realMid);
        }
    }

    public String getMid() {
        return testMode ? testMid : realMid;
    }

    public boolean isTestMode() {
        return testMode;
    }

    public String getBillkeyIssueUrl() {
        return BILLKEY_ISSUE_URL;
    }

    public String nowTimestamp() {
        return LocalDateTime.now().format(TIMESTAMP_FORMAT);
    }

    /** 빌키 발급 요청 hashData = SHA512(price + mid + orderId + timestamp + INILitekey) — 문서 표기 그대로 */
    public String generateBillKeyRequestHash(String price, String orderId, String timestamp) {
        String iniliteKey = testMode ? testIniliteKey : realIniliteKey;
        if (iniliteKey == null || iniliteKey.isBlank()) {
            throw new IllegalStateException("이니시스 INILite Key(inicis.inilite-key)가 설정되지 않았습니다.");
        }
        return sha512Hex(price + getMid() + orderId + timestamp + iniliteKey);
    }

    /**
     * 정기 청구(빌링승인) — 발급된 billKey로 실제 결제 실행.
     * hashData = SHA512(INIAPIKey + mid + type + timestamp + data), data는 JSON 직렬화 문자열.
     *
     * @return 이니시스 tid (승인 성공 시)
     */
    public String chargeBillingKey(String billKey, String moid, int amount,
            String buyerName, String buyerEmail, String buyerTel, String goodName) {
        String apiKey = testMode ? testApiKey : realApiKey;
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("이니시스 INIAPI Key(inicis.billing-api-key)가 설정되지 않아 정기결제를 청구할 수 없습니다.");
        }

        String mid = getMid();
        String timestamp = nowTimestamp();
        String type = "billing";

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("url", "https://ttwijang.kr");
        data.put("moid", moid);
        data.put("goodName", truncate(goodName, 80));
        data.put("buyerName", truncate(buyerName, 80));
        // 문서 제약: buyerEmail은 "@", "." 외 특수문자 불가
        data.put("buyerEmail", sanitizeEmail(buyerEmail));
        data.put("buyerTel", digitsOnly(buyerTel));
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

        // ⚠️ 본문을 Map으로 넘기면 WebClient의 Jackson 인코더가 data를 **다시** 직렬화한다.
        // hashData는 위 dataJson으로 계산했으므로 두 직렬화가 한 글자라도 어긋나면 해시 검증에 실패하고,
        // 원인을 찾기가 매우 어렵다. 그래서 본문 JSON을 직접 조립해 해시를 계산한 dataJson이
        // 그대로 전송되도록 보장한다.
        String body = "{"
                + jsonField("mid", mid) + ","
                + jsonField("type", type) + ","
                + jsonField("paymethod", "card") + ","
                + jsonField("timestamp", timestamp) + ","
                + jsonField("clientIp", clientIp) + ","
                + jsonField("hashData", hashData) + ","
                + "\"data\":" + dataJson
                + "}";

        // byte[]로 넘긴다 — String을 넘기면 어떤 인코더가 잡히는지가 Spring 버전/설정에 달려 있어
        // 최악의 경우 JSON 문자열로 한 번 더 감싸질 수 있다. byte[]는 항상 원문 그대로 전송된다.
        String raw = webClient.post()
                .uri(BILLING_CHARGE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body.getBytes(StandardCharsets.UTF_8))
                .retrieve()
                .bodyToMono(String.class)
                // 타임아웃이 없으면 응답이 안 올 때 회원 잠금을 쥔 채 무기한 대기하고, 03시 배치는 그 뒤 구독을 전부 못 돈다.
                // 타임아웃은 FAILED로 기록된다(승인됐을 수 있음 — teamfee/CLAUDE.md "남은 위험" 참고)
                .block(java.time.Duration.ofSeconds(60));

        Map<?, ?> response;
        try {
            response = objectMapper.readValue(raw, Map.class);
        } catch (Exception e) {
            log.error("[TeamFee] 정기결제 응답 파싱 실패 — moid={}, raw={}", moid, raw);
            throw new IllegalStateException("이니시스 정기결제 응답을 해석할 수 없습니다.");
        }

        String resultCode = String.valueOf(response.get("resultCode"));
        if (!"00".equals(resultCode) && !"0000".equals(resultCode) && !"SUCCESS".equalsIgnoreCase(resultCode)) {
            // 실패 원인 규명에 응답 전문이 꼭 필요함 — [hashData] 계열이면 data 직렬화 문제,
            // 빌키 계열이면 normalizeBillKey(복호화) 문제로 갈린다. billKey는 로그에 남기지 않음.
            log.error("[TeamFee] 정기결제 청구 실패 — moid={}, mid={}, 응답전문={}", moid, mid, raw);
            throw new IllegalStateException("이니시스 정기결제 청구 실패: " + response.get("resultMsg"));
        }

        Object tid = response.get("tid");
        return tid != null ? String.valueOf(tid) : null;
    }

    /**
     * 빌키 발급 결과의 billkey를 실제 저장할 형태로 변환 — URL 디코드 후 AES 복호화.
     *
     * 문서: "billkey(40) — 발급된 빌링키(AES256 암호화+URL Encode), 복호화 하여 사용 필요".
     * 복호화 방식은 문서에도 공식 데모(INIbill_mo_return_new.jsp는 복호화 없이 그대로 출력)에도
     * 없어서, 2026-09-16에 실제 발급받은 암호문으로 후보를 대입해 확정했다:
     *
     *   AES/CBC/PKCS5Padding, key = INILite Key 원문 32바이트(=AES-256), IV = 16바이트 0
     *
     * 근거: (1) 결과가 정확히 40자 hex — 문서의 billkey 길이와 일치. (2) INILite 키를 쓴 후보들이
     * 뒤 24자를 공유했는데, CBC에서 IV는 첫 블록에만 영향을 주므로 키가 맞다는 뜻이고, 0 IV일 때만
     * 첫 블록까지 깨끗한 hex가 됨. (3) 키 길이 32바이트가 문서의 "AES256"과 맞아떨어짐.
     *
     * 복호화 전에는 청구가 [1195] "빌링 미등록 거래"로 실패했다(암호문을 빌키로 보냈으니 당연).
     */
    public String normalizeBillKey(String rawBillKey) {
        if (rawBillKey == null || rawBillKey.isBlank()) {
            throw new IllegalStateException("이니시스 응답에 빌키가 없습니다.");
        }

        String decoded = urlDecodeIfNeeded(rawBillKey.trim());

        // 이니시스가 정책을 바꿔 평문을 그대로 주는 경우 대비 — 이미 빌키 형태면 복호화하지 않음
        if (decoded.matches("[0-9a-fA-F]{40}")) {
            return decoded;
        }

        return decryptBillKey(decoded);
    }

    /**
     * ⚠️ 무조건 URL 디코드하면 안 된다. returnUrl은 폼 POST라 서블릿 컨테이너가 이미 본문을
     * 디코드해서 넘겨주는데, 여기서 또 디코드하면 **base64의 '+'가 공백으로 바뀌어** 빌키가 깨진다
     * (`Illegal base64 character 20`). 2026-09-16에 실제로 터졌고, 그 전 빌키는 우연히 '+'가 없어서
     * 통과했던 것 — '+'가 들어간 빌키에서만 재현되니 눈에 잘 안 띈다.
     *
     * base64에는 '%'가 절대 나오지 않으므로, '%'가 있으면 아직 인코딩된 상태로 보고 그때만 디코드한다.
     */
    private String urlDecodeIfNeeded(String value) {
        if (value.indexOf('%') >= 0) {
            try {
                return URLDecoder.decode(value, StandardCharsets.UTF_8);
            } catch (Exception e) {
                return value;
            }
        }
        // 어딘가에서 이미 '+'가 공백으로 바뀐 채 넘어온 경우의 복구.
        // base64에 공백은 올 수 없으므로 여기 있는 공백은 '+'가 망가진 것뿐이다.
        return value.indexOf(' ') >= 0 ? value.replace(' ', '+') : value;
    }

    private String decryptBillKey(String encrypted) {
        String iniliteKey = testMode ? testIniliteKey : realIniliteKey;
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(iniliteKey.getBytes(StandardCharsets.UTF_8), "AES"),
                    new IvParameterSpec(new byte[16]));
            String billKey = new String(
                    cipher.doFinal(Base64.getDecoder().decode(encrypted)), StandardCharsets.UTF_8);

            // 복호화가 조용히 실패해 쓰레기 값을 저장하면 이후 청구가 전부 [1195]로 죽는다.
            // 형태가 어긋나면 저장 전에 여기서 막는 게 낫다.
            if (!billKey.matches("[0-9a-fA-F]{40}")) {
                throw new IllegalStateException("복호화 결과가 빌키 형식이 아닙니다(길이=" + billKey.length() + ")");
            }
            return billKey;
        } catch (Exception e) {
            log.error("[TeamFee] 빌키 복호화 실패 — testMode={}, 원인={}", testMode, e.getMessage());
            throw new IllegalStateException("빌키 복호화에 실패했습니다.", e);
        }
    }

    // ─────────────────────────────────────────────
    // 입력값 정규화 — 문서상 제약을 어기면 정상 카드인데도 청구가 거절될 수 있음
    // ─────────────────────────────────────────────

    /** buyerEmail: "@", "." 외 특수문자 불가(문서 명시). 실제 이메일엔 _ - + 가 흔해서 걸러내야 함. */
    private String sanitizeEmail(String email) {
        if (email == null) return "noemail@ttwijang.kr";
        String cleaned = email.replaceAll("[^A-Za-z0-9@.]", "");
        return cleaned.contains("@") ? cleaned : "noemail@ttwijang.kr";
    }

    private String digitsOnly(String tel) {
        if (tel == null) return "01000000000";
        String cleaned = tel.replaceAll("\\D", "");
        return cleaned.isEmpty() ? "01000000000" : cleaned;
    }

    private String truncate(String value, int maxLength) {
        if (value == null) return "";
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private String jsonField(String key, String value) {
        try {
            return objectMapper.writeValueAsString(key) + ":" + objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("정기결제 요청 본문 조립 실패", e);
        }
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
