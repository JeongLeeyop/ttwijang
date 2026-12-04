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

        /**
         * 제공기간을 담은 JSON 문자열 — {"period":"yyyyMMdd"}.
         * ⚠️ 공식 데모(INIbill_mo_req_new.jsp)는 이 값을 `&quot;`로 이스케이프하지만 그건 JSP가 값을
         * HTML 속성 안에 넣기 때문이고, 브라우저가 파싱하며 되돌려서 실제로는 평문 JSON이 전송된다.
         * 프론트는 input.value에 직접 대입(HTML 파싱 없음)하므로 이 값을 **그대로** 넣어야 한다.
         */
        private String customData;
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

        /**
         * 카드(빌키)는 등록됐는데 첫 달 청구만 남은 상태(구독 PENDING).
         * 이 경우 카드를 다시 등록시킬 게 아니라 결제 재시도로 유도해야 한다.
         */
        private boolean firstChargePending;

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

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "팀원별 회비 납부 현황 (운영자 팀 설정 화면)")
    public static class MemberFeeStatus {
        private String userUid;
        private String userName;
        private String profileImageUrl;
        private String role;      // OWNER, MANAGER, MEMBER
        private String status;    // APPROVED, LEAVE_PENDING, PAYMENT_PENDING
        private LocalDateTime joinedDate;
        /** 가입비 납부 여부 — 팀에 가입비가 없거나 가입비 기능이 꺼져 있으면 null */
        private Boolean joinFeePaid;
        /** 월 회비 정기결제 상태 — ACTIVE | PENDING | CANCELLED | NONE(등록 안 함). 팀에 월 회비가 없으면 null */
        private String subscriptionStatus;
        /** 이번 달 월 회비 납부 여부 — 팀에 월 회비가 없으면 null */
        private Boolean currentMonthPaid;
        private LocalDateTime lastPaidDate;
        private Integer lastPaidAmount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "팀 월별 수입 조회 — 정산 기준(SettlementRepository.SETTLEMENT_ITEMS)과 동일한 집계")
    public static class MonthlyReport {
        private String period;
        private Long totalAmount;
        private Long joinFeeAmount;
        private Long joinFeeCount;
        private Long monthlyFeeAmount;
        private Long monthlyFeeCount;
        private Long matchAmount;
        private Long matchCount;
        /** 광고비(후원) — 2026-11-01 이후 결제분부터 */
        private Long sponsorshipAmount;
        private Long sponsorshipCount;
        /** 정산 수수료율(%) · 수수료 · 송금 수수료 · 실지급액 — 정산서가 있으면 확정값, 없으면 현재 설정 기준 예상값 */
        private java.math.BigDecimal feeRate;
        private Long feeAmount;
        private Long transferFee;
        private Long payoutAmount;
        /** 매치 참가비는 경기 완료 후 이 일수가 지나야 집계됨 */
        private Integer settlementDays;
        /** 정산 상태 — NONE(정산서 없음) | PENDING | REQUESTING | REQUESTED | FAILED | COMPLETED */
        private String settlementStatus;
        /** 이니시스 지급일 yyyyMMdd (지급 요청 후에만) */
        private String payoutDate;
        private List<com.ttwijang.cms.api.settlement.dto.SettlementDto.ItemResponse> items;
    }
}
