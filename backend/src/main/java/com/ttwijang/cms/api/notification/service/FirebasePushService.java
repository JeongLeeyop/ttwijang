package com.ttwijang.cms.api.notification.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.ttwijang.cms.api.user.repository.UserFcmTokenRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * FCM 푸시 발송 — 실패해도 예외를 던지지 않음(best-effort).
 * DB 알림 저장(NotificationService)이 주된 기록이고, 푸시는 부가 기능.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FirebasePushService {

    private final UserFcmTokenRepository userFcmTokenRepository;

    /**
     * 특정 사용자에게 푸시 발송 (등록된 기기 전체)
     */
    public void sendToUser(String userUid, String title, String body, Map<String, String> data) {
        if (FirebaseApp.getApps().isEmpty()) return;

        List<com.ttwijang.cms.api.user.dto.UserFcmToken> tokens = userFcmTokenRepository.findByUserUid(userUid);
        for (com.ttwijang.cms.api.user.dto.UserFcmToken tokenEntity : tokens) {
            send(userUid, tokenEntity.getToken(), title, body, data);
        }
    }

    private void send(String userUid, String token, String title, String body, Map<String, String> data) {
        if (token == null || token.isBlank()) return;

        Message.Builder builder = Message.builder()
                .setToken(token)
                .setNotification(Notification.builder()
                        .setTitle(title)
                        .setBody(body)
                        .build());
        if (data != null) {
            builder.putAllData(data);
        }

        try {
            FirebaseMessaging.getInstance().send(builder.build());
        } catch (FirebaseMessagingException e) {
            if (e.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED
                    || e.getMessagingErrorCode() == MessagingErrorCode.INVALID_ARGUMENT) {
                log.info("[FCM] 유효하지 않은 토큰 삭제: userUid={}", userUid);
                userFcmTokenRepository.deleteByTokenAndUserUid(token, userUid);
            } else {
                log.warn("[FCM] 푸시 발송 실패 — userUid={}, error={}", userUid, e.getMessage());
            }
        } catch (Exception e) {
            log.warn("[FCM] 푸시 발송 중 알 수 없는 오류 — userUid={}, error={}", userUid, e.getMessage());
        }
    }
}
