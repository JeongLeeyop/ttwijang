package com.ttwijang.cms.api.settlement.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import com.ttwijang.cms.entity.TeamPayoutAccount;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * KG이니시스 지급대행(AML) — manual.inicis.com/iniweb/opmall_aml.html 기준.
 *
 * - 헤더: X-API-KEY(가맹점관리자 ▶ 부가서비스 연동 KEY ▶ 지급대행 서비스), X-Request-ID(요청마다 고유, 중복 시 EH06)
 * - "ENC" 표시 필드는 암호화가 아니라 **UTF-8 Base64 인코딩**이다(문서 popup "Base64 Encoder, Decoder 예시").
 * - userHash = HEX(SHA-256(yyyyMMdd + idMerchant + 계좌번호 평문 + X-API-KEY)), 소문자.
 *   문서 예제값(20250605/merchantID/1234567890/AB12…78 → 57f87ec0…d9b7)으로 직접 재계산해 일치 확인(2026-10).
 *
 * 응답 판정:
 * - 응답 JSON을 받으면 {@link Result}로 돌려준다(성공/실패 판정은 호출부가 code로).
 * - 응답을 못 받았거나(타임아웃·연결 끊김) 해석할 수 없으면 {@link UncertainResultException} —
 *   **이니시스에 접수됐는지 알 수 없는 상태**이므로 호출부는 절대 자동 재시도하면 안 된다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InicisPayoutClient {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter REQUEST_ID_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    /** 지급요청 등록/삭제 성공. SB05 = "고객확인이행 대상입니다. 지급요청 데이터 등록은 성공하였습니다." */
    public static final List<String> PAYREQ_SUCCESS = Arrays.asList("SB01", "SB05");
    public static final String PAYREQ_DELETE_SUCCESS = "SB03";
    public static final List<String> UPSERT_SUCCESS = Arrays.asList("SA01", "SA02");
    /** 송금결과 clPay 성공 */
    public static final String REMIT_SUCCESS = "01";

    /** 차수구분 — 0: 익일지급. 당일지급(2)·비영업일(3)은 별도 계약이 필요해 쓰지 않는다 */
    private static final String CL_SERVICE_NEXT_DAY = "0";
    private static final String SVC_TYPE_PAY = "REQ";

    private final WebClient webClient;

    @Value("${inicis.payout.base-url:https://apiwi.inicis.com/rest/api/openmall}")
    private String baseUrl;

    /** 지급대행이 계약된 MID — 일반결제 MID와 같다고 가정, 다르면 inicis.payout.mid로 분리 */
    @Value("${inicis.payout.mid:${inicis.mid}}")
    private String mid;

    @Value("${inicis.payout.api-key:}")
    private String apiKey;

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String getMid() {
        return mid;
    }

    // ─────────────────────────────────────────────
    // API
    // ─────────────────────────────────────────────

    /** 서브몰 정보 등록(INS)/수정(UPD) */
    public Result upsertSubMall(TeamPayoutAccount account, boolean update) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("idMerchant", mid);
        body.put("idMall", account.getMallId());
        body.put("clId", "2"); // 2: sub mall
        if (account.getBusinessNo() != null && !account.getBusinessNo().isBlank()) {
            body.put("noComp", account.getBusinessNo());
        }
        body.put("nmComp", account.getCompanyName());
        body.put("nmBoss", b64(account.getBossName()));
        body.put("nmRegist", b64(account.getAccountHolder()));
        body.put("cdBank", account.getBankCode());
        body.put("noAcct", b64(account.getAccountNo()));
        body.put("noTel", b64(account.getPhone()));
        body.put("noEmail", b64(account.getEmail()));
        body.put("bthDt", b64(account.getBirthDate()));
        body.put("svcDmlCd", update ? "UPD" : "INS");
        body.put("svcType", SVC_TYPE_PAY);
        body.put("userHash", userHash(account.getAccountNo()));
        return call(HttpMethod.POST, "/upsert", body, newRequestId());
    }

    /**
     * 지급 요청 등록. requestId는 호출부가 미리 만들어 DB에 남긴 값을 넘긴다(이니시스 문의 시 추적용).
     * 금액은 원 단위 정수 문자열 — 전문이 모든 필드를 byte 길이로 정의하고 있어 문자열로 보낸다.
     */
    public Result requestPayout(String mallId, String payDate, long amount, String requestId) {
        return call(HttpMethod.POST, "/payreq", payreqBody(mallId, payDate, amount, "INS"), requestId);
    }

    /** 지급 요청 삭제 — 지급일 전에만 의미 있음 */
    public Result deletePayout(String mallId, String payDate, long amount) {
        return call(HttpMethod.POST, "/payreq", payreqBody(mallId, payDate, amount, "DEL"), newRequestId());
    }

    /** 송금결과 조회 — data는 행 배열. 결과 없음은 SC02 */
    public Result getPayoutResults(String startDate, String endDate) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("idMerchant", mid);
        params.put("startDtPay", startDate);
        params.put("endDtPay", endDate);
        params.put("clService", CL_SERVICE_NEXT_DAY);
        params.put("svcType", SVC_TYPE_PAY);
        return call(HttpMethod.GET, "/payresult", params, newRequestId());
    }

    /** 잔액대사 — data.totalAmt(잔액) */
    public Result getBalance(String startDate, String endDate) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("idMerchant", mid);
        params.put("startDtPay", startDate);
        params.put("endDtPay", endDate);
        return call(HttpMethod.GET, "/paycheck", params, newRequestId());
    }

    /** 서브몰 AML 상태 조회 — data.amlExmnYn(B 심사보류/F 경과/G 심사중/I 진행중/N 대기/Y 심사완료) */
    public Result getAmlStatus(String mallId) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("idMerchant", mid);
        params.put("idMall", mallId);
        params.put("svcType", SVC_TYPE_PAY);
        return call(HttpMethod.GET, "/amlstatus", params, newRequestId());
    }

    /** X-Request-ID — 문서 샘플 형식: UUID + "-" + KST yyyyMMddHHmmssSSS (54 byte) */
    public String newRequestId() {
        return UUID.randomUUID() + "-" + ZonedDateTime.now(KST).format(REQUEST_ID_TIME);
    }

    // ─────────────────────────────────────────────
    // 내부
    // ─────────────────────────────────────────────

    private Map<String, Object> payreqBody(String mallId, String payDate, long amount, String dml) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("idMerchant", mid);
        body.put("idMall", mallId);
        body.put("dtPay", payDate);
        body.put("amtSupply", String.valueOf(amount));
        body.put("clService", CL_SERVICE_NEXT_DAY);
        body.put("svcDmlCd", dml);
        body.put("svcType", SVC_TYPE_PAY);
        return body;
    }

    /**
     * GET 조회 API(payresult/paycheck/amlstatus)는 문서가 GET + JSON Content-Type만 명시하고 파라미터 위치는
     * 밝히지 않아 쿼리스트링과 JSON 본문에 **둘 다** 싣는다. 운영에서 EB01(필수항목 누락)이 나면 이 부분을 확인할 것.
     */
    @SuppressWarnings("unchecked")
    private Result call(HttpMethod method, String path, Map<String, Object> body, String requestId) {
        if (!isConfigured()) {
            throw new IllegalStateException("이니시스 지급대행 API KEY(inicis.payout.api-key)가 설정되지 않았습니다.");
        }
        UriComponentsBuilder uri = UriComponentsBuilder.fromHttpUrl(baseUrl + path);
        if (method == HttpMethod.GET) {
            body.forEach((k, v) -> uri.queryParam(k, v));
        }

        Map<String, Object> response;
        try {
            response = webClient.method(method)
                    .uri(uri.encode().build().toUri())
                    .contentType(new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8))
                    .header("X-API-KEY", apiKey)
                    .header("X-Request-ID", requestId)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();
        } catch (WebClientResponseException e) {
            // HTTP 오류여도 본문에 code/msg가 있으면 이니시스가 판정한 결과다
            Map<String, Object> errorBody = parseErrorBody(e);
            if (errorBody != null && errorBody.get("code") != null) {
                response = errorBody;
            } else {
                log.error("[InicisPayout] {} {} HTTP {} — 본문 해석 불가: {}", method, path, e.getRawStatusCode(),
                        e.getResponseBodyAsString());
                throw new UncertainResultException("이니시스 응답을 해석할 수 없습니다 (HTTP " + e.getRawStatusCode() + ")", e);
            }
        } catch (Exception e) {
            log.error("[InicisPayout] {} {} 통신 실패 — requestId={}, error={}", method, path, requestId, e.getMessage());
            throw new UncertainResultException("이니시스 응답을 받지 못했습니다: " + e.getMessage(), e);
        }

        if (response == null || response.get("code") == null) {
            throw new UncertainResultException("이니시스 응답에 결과코드가 없습니다", null);
        }
        Result result = new Result(String.valueOf(response.get("code")),
                response.get("msg") != null ? String.valueOf(response.get("msg")) : "",
                response.get("data"), requestId);
        log.info("[InicisPayout] {} {} → {} {} (requestId={})", method, path, result.getCode(), result.getMsg(), requestId);
        return result;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseErrorBody(WebClientResponseException e) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readValue(e.getResponseBodyAsString(), Map.class);
        } catch (Exception ignore) {
            return null;
        }
    }

    private String userHash(String accountNo) {
        String plain = ZonedDateTime.now(KST).format(DATE) + mid + accountNo + apiKey;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(plain.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("userHash 생성 실패", e);
        }
    }

    private static String b64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    @Getter
    @RequiredArgsConstructor
    public static class Result {
        private final String code;
        private final String msg;
        /** payresult: List&lt;Map&gt;, paycheck/amlstatus: Map, 나머지: null */
        private final Object data;
        private final String requestId;

        public boolean isCode(List<String> codes) {
            return codes.contains(code);
        }

        @SuppressWarnings("unchecked")
        public List<Map<String, Object>> dataList() {
            return data instanceof List ? (List<Map<String, Object>>) data : Collections.emptyList();
        }

        @SuppressWarnings("unchecked")
        public Map<String, Object> dataMap() {
            return data instanceof Map ? (Map<String, Object>) data : Collections.emptyMap();
        }
    }

    /** 이니시스가 요청을 받았는지 알 수 없음 — 자동 재시도 금지 */
    public static class UncertainResultException extends RuntimeException {
        public UncertainResultException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
