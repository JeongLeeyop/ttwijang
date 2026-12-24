package com.ttwijang.cms.api.user.controller;

import java.util.Map;

import org.json.JSONObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.ttwijang.cms.api.user.service.ClientUserService;
import com.ttwijang.cms.oauth.soical.apple.AppleTokenVerifier;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sign in with Apple 서버 간 알림 수신 (Apple Developer > Identifiers > Sign in with Apple > Server-to-Server Notification Endpoint).
 * 요청 본문: {"payload": "<Apple 서명 JWT>"}, JWT의 events 클레임(JSON 문자열)에 type/sub가 들어 있다.
 * Apple은 2xx가 아니면 재시도하므로, 서명 검증 실패만 400으로 돌려주고 처리 결과와 무관하게 200 응답.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class AppleNotificationController {

    private final AppleTokenVerifier appleTokenVerifier;

    private final ClientUserService clientUserService;

    @PostMapping("/api/client/apple/notifications")
    public ResponseEntity<Void> receive(@RequestBody Map<String, String> body) {
        Claims claims;
        try {
            claims = appleTokenVerifier.verify(body.get("payload"));
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("[Apple 알림] 서명 검증 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        }

        JSONObject events = new JSONObject(claims.get("events", String.class));
        String type = events.getString("type");
        String sub = events.getString("sub");
        log.info("[Apple 알림] type={}, sub={}", type, sub);

        switch (type) {
            case "account-delete":
                clientUserService.withdrawByAppleAccountDelete(sub);
                break;
            case "consent-revoked":
                clientUserService.logoutByAppleConsentRevoked(sub);
                break;
            default:
                // email-disabled / email-enabled — Apple 로그인 사용자는 이메일을 별도 입력받아 쓰므로 처리 없음
                break;
        }
        return ResponseEntity.ok().build();
    }
}
