package com.ttwijang.cms.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import javax.annotation.PostConstruct;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

import lombok.extern.slf4j.Slf4j;

/**
 * Firebase Admin SDK 초기화 — FCM 푸시 발송에 사용.
 * 서비스 계정 키 파일이 없으면(로컬 개발 환경 등) 경고만 남기고 넘어감 — 앱 구동 자체는 막지 않음.
 * 키 탐색 순서: credentials-path(파일 → classpath) → classpath의 *firebase-adminsdk*.json(jar에 포함된 키).
 * 마지막 단계가 없으면 운영 서버에 외부 키 파일이 없을 때 알림은 저장되는데 푸시만 조용히 안 나가는 문제가 생김.
 * 실제 키 파일은 Firebase 콘솔 > 프로젝트 설정 > 서비스 계정 > 새 비공개 키 생성 에서 발급.
 */
@Slf4j
@Configuration
public class FirebaseConfig {

    @Value("${firebase.credentials-path:firebase-service-account.json}")
    private String credentialsPath;

    @PostConstruct
    public void initialize() {
        if (!FirebaseApp.getApps().isEmpty()) {
            return;
        }
        try (InputStream credentials = resolveCredentialsStream()) {
            if (credentials == null) {
                log.error("[Firebase] 서비스 계정 키 파일을 찾을 수 없어 FCM 푸시를 비활성화합니다. (경로: {})", credentialsPath);
                return;
            }
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(credentials))
                    .build();
            FirebaseApp.initializeApp(options);
            log.info("[Firebase] 초기화 완료");
        } catch (IOException e) {
            log.error("[Firebase] 초기화 실패 — FCM 푸시가 비활성화됩니다: {}", e.getMessage());
        }
    }

    private InputStream resolveCredentialsStream() throws IOException {
        java.io.File file = new java.io.File(credentialsPath);
        if (file.exists()) {
            return new FileInputStream(file);
        }
        Resource classpathResource = new ClassPathResource(credentialsPath);
        if (classpathResource.exists()) {
            return classpathResource.getInputStream();
        }
        Resource[] bundled = new PathMatchingResourcePatternResolver().getResources("classpath*:*firebase-adminsdk*.json");
        if (bundled.length > 0) {
            log.warn("[Firebase] {} 없음 — jar에 포함된 키({})로 초기화합니다.", credentialsPath, bundled[0].getFilename());
            return bundled[0].getInputStream();
        }
        return null;
    }
}
