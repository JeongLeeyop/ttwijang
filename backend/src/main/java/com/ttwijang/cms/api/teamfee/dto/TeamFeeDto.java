package com.ttwijang.cms.api.teamfee.dto;

import java.time.LocalDateTime;
import java.util.List;

import javax.validation.constraints.NotBlank;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

public class TeamFeeDto {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정기결제(빌키 발급) 준비 요청")
    public static class PrepareRequest {
        @NotBlank(message = "팀 UID는 필수입니다")
        private String teamUid;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정기결제 준비 응답 — 프론트에서 이니시스 이니라이트페이 hidden form에 그대로 채워 제출")
    public static class PrepareResponse {
        private String teamUid;
        private String teamName;
        private Integer monthlyFee;

        private String mid;
        private String orderId;
        private String price;
        private String goodName;
        private String buyerName;
        private String buyerEmail;
        private String buyerTel;
        private String timestamp;
        private String hashData;
        private String returnUrl;
        private String clientIp;
        private String url;
        private String merchantRedirectData;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "나의 팀 회비 결제 상태 (마이페이지 정기결제 관리 화면용)")
    public static class StatusResponse {
        // 회비팀 가입 승인은 됐지만 결제가 남아있는(PAYMENT_PENDING) 경우
        private boolean paymentPending;
        private String pendingTeamUid;
        private String pendingTeamName;
        private Integer pendingJoinFee;
        private Integer pendingMonthlyFee;

        // PAYMENT_PENDING 상태에서 아직 남아있는 결제 단계
        private boolean joinFeeRequired;
        private boolean monthlyFeeRequired;

        // 구독 정보 (있는 경우)
        private String teamUid;
        private String subscriptionStatus; // ACTIVE, CANCELLED, null(구독 이력 없음)
        private String teamName;
        private Integer monthlyFee;
        private String cardCompany;
        private String cardNumberMasked;
        private Integer billingDay;
        private LocalDateTime subscribedDate;

        private List<PaymentHistoryItem> recentPayments;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정기결제 청구 내역 항목")
    public static class PaymentHistoryItem {
        private String period;
        private Integer amount;
        private String status; // PAID, FAILED
        private LocalDateTime paidDate;
        private String failReason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "이니시스 빌키 발급 결과(returnUrl) 처리 결과 — 프론트 결과 페이지 리다이렉트용")
    public static class BillingReturnResult {
        private boolean success;
        private String message;
        private Integer amount;
        private String teamName;
    }
}
