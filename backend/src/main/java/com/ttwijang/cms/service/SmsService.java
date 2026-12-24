package com.ttwijang.cms.service;

import com.ttwijang.cms.config.SmsConfig;
import com.ttwijang.cms.dto.sms.SmsResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;

/**
 * SMS 전송 서비스
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmsService {
    
    private final SmsConfig smsConfig;
    private final StringRedisTemplate redisTemplate;
    private final WebClient webClient;
    
    private static final String VERIFICATION_CODE_PREFIX = "SMS_VERIFY:";
    /** 인증 성공 표시 — 가입·아이디 찾기·비밀번호 재설정·번호 변경에서 서버가 직접 확인한다(2026-12-04) */
    private static final String VERIFIED_PREFIX = "SMS_VERIFIED:";
    private static final int VERIFIED_EXPIRATION_MINUTES = 30;
    /** 인증번호 오입력 횟수 — 한도를 넘으면 그 인증번호를 폐기(무차별 대입 방지) */
    private static final String ATTEMPT_PREFIX = "SMS_ATTEMPT:";
    private static final int MAX_VERIFY_ATTEMPTS = 5;
    private static final int VERIFICATION_CODE_LENGTH = 6;
    private static final int VERIFICATION_CODE_EXPIRATION_MINUTES = 3;
    private static final SecureRandom RANDOM = new SecureRandom();
    
    /**
     * 인증번호 SMS 전송
     */
    public SmsResponse sendVerificationCode(String phoneNumber) {
        // 하이픈 제거
        String cleanPhoneNumber = phoneNumber.replaceAll("-", "");

        // 발송 제한(2026-12-04) — 비로그인 공개 API라 제한이 없으면 아무 번호로 문자를 무제한 보내 문자 비용이 나가고
        // 그 번호 주인은 문자 폭탄을 받는다. 같은 번호 50초 간격(화면 재발송 대기 60초), 하루 10회.
        Boolean first = redisTemplate.opsForValue().setIfAbsent(
                "SMS_COOLDOWN:" + cleanPhoneNumber, "1", 50, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(first)) {
            throw new IllegalArgumentException("잠시 후 다시 요청해주세요.");
        }
        String dailyKey = "SMS_DAILY:" + cleanPhoneNumber;
        Long sentToday = redisTemplate.opsForValue().increment(dailyKey);
        Long ttl = redisTemplate.getExpire(dailyKey);
        if ((sentToday != null && sentToday == 1) || ttl == null || ttl < 0) {
            // 만료 설정이 빠지면 그 번호가 영구 차단되므로 TTL이 없을 때마다 다시 건다
            redisTemplate.expire(dailyKey, 24, TimeUnit.HOURS);
        }
        if (sentToday != null && sentToday > 10) {
            throw new IllegalArgumentException("오늘 인증번호 요청 횟수를 초과했습니다. 내일 다시 시도해주세요.");
        }
        
        // 인증번호 생성 (6자리)
        String verificationCode = generateVerificationCode();
        
        // Redis에 인증번호 저장 (3분 유효)
        String redisKey = VERIFICATION_CODE_PREFIX + cleanPhoneNumber;
        redisTemplate.opsForValue().set(
            redisKey, 
            verificationCode, 
            VERIFICATION_CODE_EXPIRATION_MINUTES, 
            TimeUnit.MINUTES
        );
        
        log.info("인증번호 생성 - 전화번호: {}, Redis Key: {}", cleanPhoneNumber, redisKey);
        if ("Y".equalsIgnoreCase(smsConfig.getTestmode())) {
            // 테스트 모드(실제 발송 안 함)에서만 개발 확인용으로 인증번호를 남긴다 — 운영 로그에 인증번호가 남으면 로그 열람자가 가로챌 수 있다
            log.info("[SMS 테스트모드] 인증번호: {}", verificationCode);
        }
        
        // SMS 메시지 내용
        String message = String.format(
            "[뛰장] 인증번호는 [%s]입니다. %d분 이내에 입력해주세요.",
            verificationCode,
            VERIFICATION_CODE_EXPIRATION_MINUTES
        );
        
        // 알리고 SMS 전송
        return sendSms(cleanPhoneNumber, message);
    }
    
    /**
     * 인증번호 검증
     */
    public boolean verifyCode(String phoneNumber, String code) {
        // 하이픈 제거
        String cleanPhoneNumber = phoneNumber.replaceAll("-", "");
        
        // Redis에서 인증번호 조회
        String redisKey = VERIFICATION_CODE_PREFIX + cleanPhoneNumber;
        String savedCode = redisTemplate.opsForValue().get(redisKey);
        
        log.info("인증번호 검증 - 전화번호: {}", cleanPhoneNumber);
        
        // 인증번호 일치 확인
        if (savedCode != null && savedCode.equals(code)) {
            // 인증 성공 시 Redis에서 삭제
            redisTemplate.delete(redisKey);
            redisTemplate.delete(ATTEMPT_PREFIX + cleanPhoneNumber);
            redisTemplate.opsForValue().set(VERIFIED_PREFIX + cleanPhoneNumber, "1",
                    VERIFIED_EXPIRATION_MINUTES, TimeUnit.MINUTES);
            log.info("인증번호 검증 성공 - 전화번호: {}", cleanPhoneNumber);
            return true;
        }

        // 오입력 횟수 제한 — 없으면 3분 안에 6자리(100만 가지)를 계속 대입할 수 있었다
        if (savedCode != null) {
            Long attempts = redisTemplate.opsForValue().increment(ATTEMPT_PREFIX + cleanPhoneNumber);
            redisTemplate.expire(ATTEMPT_PREFIX + cleanPhoneNumber, VERIFICATION_CODE_EXPIRATION_MINUTES, TimeUnit.MINUTES);
            if (attempts != null && attempts >= MAX_VERIFY_ATTEMPTS) {
                redisTemplate.delete(redisKey);
                redisTemplate.delete(ATTEMPT_PREFIX + cleanPhoneNumber);
                log.warn("인증번호 오입력 한도 초과로 폐기 - 전화번호: {}", cleanPhoneNumber);
            }
        }

        log.warn("인증번호 검증 실패 - 전화번호: {}", cleanPhoneNumber);
        return false;
    }

    /**
     * 이 번호가 최근(30분) SMS 인증을 통과했는지 확인한다. 통과하지 않았으면 예외.
     * 클라이언트 화면의 "인증완료" 상태만 믿으면 API를 직접 호출해 인증을 건너뛸 수 있었다(2026-12-04).
     */
    public void assertVerified(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isEmpty()
                || !Boolean.TRUE.equals(redisTemplate.hasKey(VERIFIED_PREFIX + phoneNumber.replaceAll("-", "")))) {
            throw new IllegalArgumentException("휴대폰 인증을 먼저 완료해주세요.");
        }
    }

    /** 인증 표시 소진 — 가입·재설정 등 한 번 쓰고 나면 같은 인증으로 다시 쓰지 못하게 한다 */
    public void consumeVerified(String phoneNumber) {
        if (phoneNumber != null) {
            redisTemplate.delete(VERIFIED_PREFIX + phoneNumber.replaceAll("-", ""));
        }
    }
    
    /**
     * 알리고 SMS API 호출
     */
    private SmsResponse sendSms(String receiver, String message) {
        try {
            // 요청 파라미터 구성
            MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
            formData.add("key", smsConfig.getApiKey());
            formData.add("user_id", smsConfig.getUserId());
            formData.add("sender", smsConfig.getSender());
            formData.add("receiver", receiver);
            formData.add("msg", message);
            formData.add("msg_type", "SMS");
            formData.add("testmode_yn", smsConfig.getTestmode());
            
            log.info("SMS 전송 요청 - receiver: {}, sender: {}, testmode: {}", 
                     receiver, smsConfig.getSender(), smsConfig.getTestmode());
            // formData에는 API 키·인증번호가 있어 로그에 남기지 않는다
            
            // 알리고 API 호출 (JSON 또는 String 응답 처리)
            String responseBody = webClient.post()
                .uri(smsConfig.getApiUrl() + "/send/")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(formData))
                .retrieve()
                .bodyToMono(String.class)
                .block();
            
            log.info("SMS 전송 원본 응답: {}", responseBody);
            
            // HTML 응답인 경우 (에러)
            if (responseBody != null && responseBody.trim().startsWith("<")) {
                log.error("SMS API 호출 실패 - HTML 응답 수신: {}", 
                          responseBody.substring(0, Math.min(200, responseBody.length())));
                return SmsResponse.builder()
                    .resultCode(-998)
                    .message("SMS API 호출 실패: 잘못된 요청 파라미터")
                    .build();
            }
            
            // JSON 응답 파싱
            if (responseBody != null && responseBody.contains("{")) {
                // 간단한 JSON 파싱 (Jackson 사용 가능하면 ObjectMapper 사용)
                SmsResponse response = parseJsonResponse(responseBody);
                
                if (response != null) {
                    log.info("SMS 전송 응답 - resultCode: {}, message: {}, msgId: {}", 
                             response.getResultCode(), response.getMessage(), response.getMsgId());
                    
                    if (response.getResultCode() != null && response.getResultCode() < 0) {
                        log.error("SMS 전송 실패 - resultCode: {}, message: {}", 
                                  response.getResultCode(), response.getMessage());
                    }
                    return response;
                }
            }
            
            // 파싱 실패
            return SmsResponse.builder()
                .resultCode(-997)
                .message("SMS API 응답 파싱 실패")
                .build();
            
        } catch (Exception e) {
            log.error("SMS 전송 중 오류 발생 - receiver: {}, error: {}", receiver, e.getMessage(), e);
            return SmsResponse.builder()
                .resultCode(-999)
                .message("SMS 전송 중 오류가 발생했습니다: " + e.getMessage())
                .build();
        }
    }
    
    /**
     * JSON 응답 간단 파싱
     */
    private SmsResponse parseJsonResponse(String json) {
        try {
            // 간단한 정규식 파싱 (production에서는 ObjectMapper 사용 권장)
            Integer resultCode = extractIntValue(json, "result_code");
            String message = extractStringValue(json, "message");
            String msgId = extractStringValue(json, "msg_id");
            Integer successCnt = extractIntValue(json, "success_cnt");
            Integer errorCnt = extractIntValue(json, "error_cnt");
            String msgType = extractStringValue(json, "msg_type");
            
            return SmsResponse.builder()
                .resultCode(resultCode)
                .message(message)
                .msgId(msgId)
                .successCnt(successCnt)
                .errorCnt(errorCnt)
                .msgType(msgType)
                .build();
        } catch (Exception e) {
            log.error("JSON 파싱 실패: {}", e.getMessage());
            return null;
        }
    }
    
    private Integer extractIntValue(String json, String key) {
        try {
            String pattern = "\"" + key + "\"\\s*:\\s*(-?\\d+)";
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern);
            java.util.regex.Matcher m = p.matcher(json);
            if (m.find()) {
                return Integer.parseInt(m.group(1));
            }
        } catch (Exception e) {
            log.debug("Int 값 추출 실패 - key: {}", key);
        }
        return null;
    }
    
    private String extractStringValue(String json, String key) {
        try {
            String pattern = "\"" + key + "\"\\s*:\\s*\"([^\"]+)\"";
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern);
            java.util.regex.Matcher m = p.matcher(json);
            if (m.find()) {
                return m.group(1);
            }
        } catch (Exception e) {
            log.debug("String 값 추출 실패 - key: {}", key);
        }
        return null;
    }
    
    /**
     * 6자리 인증번호 생성
     */
    private String generateVerificationCode() {
        int code = RANDOM.nextInt(1000000); // 0 ~ 999999
        return String.format("%06d", code); // 6자리로 포맷 (앞자리 0 포함)
    }
}
