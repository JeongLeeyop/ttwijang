package com.ttwijang.cms.api.cash.dto;

import java.time.LocalDateTime;
import java.util.List;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;

import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.TeamSponsorship;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

public class CashDto {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "캐시 충전 요청")
    public static class ChargeRequest {
        @NotNull(message = "충전 금액은 필수입니다")
        @Min(value = 1000, message = "최소 충전 금액은 1,000원입니다")
        @Max(value = 50000, message = "1회 최대 충전 금액은 50,000원입니다")
        @Schema(description = "충전 금액", required = true, minimum = "1000", maximum = "50000")
        private Integer amount;

        @Schema(description = "결제 수단 (CARD, BANK, KAKAO, NAVER)")
        private String paymentMethod;

        @Schema(description = "결제 참조 ID")
        private String paymentReferenceId;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "캐시 사용 요청")
    public static class UseRequest {
        @NotNull(message = "사용 금액은 필수입니다")
        @Min(value = 1, message = "최소 사용 금액은 1원입니다")
        @Schema(description = "사용 금액", required = true, minimum = "1")
        private Integer amount;

        @Schema(description = "사용 내역 설명")
        private String description;

        @Schema(description = "관련 참조 UID")
        private String referenceUid;

        @Schema(description = "참조 유형 (MATCH, GUEST, SPONSORSHIP)")
        private String referenceType;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "캐시 충전 환불 요청")
    public static class RefundRequest {
        @NotEmpty(message = "환불할 충전 거래를 선택해주세요")
        @Schema(description = "환불할 충전 거래 UID 목록", required = true)
        private List<String> transactionUids;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "캐시 지갑 응답")
    public static class WalletResponse {
        @Schema(description = "지갑 UID")
        private String uid;

        @Schema(description = "유저 UID")
        private String userUid;

        @Schema(description = "현재 잔액")
        private Integer balance;

        @Schema(description = "총 충전 금액")
        private Integer totalCharged;

        @Schema(description = "총 사용 금액")
        private Integer totalUsed;

        @Schema(description = "마지막 충전일")
        private LocalDateTime lastChargedDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "캐시 거래 내역 응답")
    public static class TransactionResponse {
        @Schema(description = "거래 UID")
        private String uid;

        @Schema(description = "지갑 UID")
        private String walletUid;

        @Schema(description = "사용자 UID")
        private String userUid;

        @Schema(description = "거래 유형")
        private CashTransaction.TransactionType transactionType;

        // REFUND는 정반대 두 경우에 쓰임 — 캐시 충전 환불(잔액 감소, CHARGE_REFUND)과
        // 매치/게스트 취소 환급(잔액 증가). 화면에서 +/- 를 가르려면 이 값이 필요함.
        @Schema(description = "관련 타입 (MATCH, GUEST, CHARGE_REFUND, TEAM_FEE 등)")
        private String referenceType;

        // 실패한 거래(예: 월 회비 자동결제 실패)도 기록으로 남기므로, 화면에서 성공 건과
        // 구분해 보여주려면 이 값이 필요함. 없으면 결제되지 않은 금액이 그대로 표시돼 오해를 준다.
        @Schema(description = "거래 상태 (PENDING, COMPLETED, FAILED, CANCELLED)")
        private CashTransaction.TransactionStatus status;

        // 환불 화면이 "환불 가능한 충전 건"을 직접 판단하지 않도록 서버 규칙(CashService.isRefundableCharge)을 그대로 내려준다
        @Schema(description = "충전 환불 가능 여부 — 7일 이내 · 미환불 · 그 충전 건을 쓰지 않은 경우만 true")
        private boolean refundable;

        @Schema(description = "금액")
        private Integer amount;

        @Schema(description = "거래 후 잔액")
        private Integer balanceAfter;

        @Schema(description = "설명")
        private String description;

        @Schema(description = "거래 일시")
        private LocalDateTime createdDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "관리자 캐시 소멸 내역")
    public static class ExpiredLogResponse {
        @Schema(description = "소멸 거래 UID (EXPIRE)")
        private String uid;

        @Schema(description = "사용자 UID")
        private String userUid;

        @Schema(description = "사용자 아이디")
        private String userId;

        @Schema(description = "사용자 이름")
        private String userName;

        @Schema(description = "소멸 사유 (EXPIRE: 유효기간 만료, WITHDRAW: 회원 탈퇴)")
        private String reason;

        @Schema(description = "소멸 금액")
        private Integer amount;

        @Schema(description = "소멸 후 잔액")
        private Integer balanceAfter;

        @Schema(description = "소멸된 원 충전/적립 건 UID")
        private String lotUid;

        @Schema(description = "원 충전/적립 유형 (CHARGE/EARN)")
        private CashTransaction.TransactionType lotType;

        @Schema(description = "원 충전/적립 일시")
        private LocalDateTime lotCreatedDate;

        @Schema(description = "소멸 기준일")
        private LocalDateTime expireDate;

        @Schema(description = "소멸 처리 일시")
        private LocalDateTime createdDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "관리자 포인트 조정 요청")
    public static class AdminAdjustRequest {
        @NotNull(message = "대상 사용자 UID는 필수입니다")
        @Schema(description = "대상 사용자 UID", required = true)
        private String userUid;

        @NotNull(message = "금액은 필수입니다")
        @Min(value = 1, message = "최소 금액은 1원입니다")
        @Schema(description = "금액", required = true, minimum = "1")
        private Integer amount;

        @NotNull(message = "유형은 필수입니다")
        @Schema(description = "EARN(지급) 또는 USE(차감)", required = true)
        private CashTransaction.TransactionType type;

        @Schema(description = "조정 사유")
        private String description;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "팀 후원 요청")
    public static class SponsorshipRequest {
        @NotNull(message = "팀 UID는 필수입니다")
        @Schema(description = "팀 UID", required = true)
        private String teamUid;

        @Schema(description = "후원 유형 (서버에서 자동 결정)")
        private TeamSponsorship.SponsorshipType sponsorshipType;

        @NotNull(message = "광고 금액은 필수입니다")
        @Min(value = 1000, message = "최소 광고 금액은 1,000원입니다")
        @Schema(description = "후원 금액", required = true)
        private Integer amount;

        @Schema(description = "후원 메시지")
        private String message;

        @Schema(description = "광고 배너 이미지 URL (선택, 팀 페이지 광고 배너 영역에 노출됨)")
        private String bannerImageUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "팀 후원 응답")
    public static class SponsorshipResponse {
        @Schema(description = "후원 UID")
        private String uid;

        @Schema(description = "팀 UID")
        private String teamUid;

        @Schema(description = "팀 이름")
        private String teamName;

        @Schema(description = "후원자 UID")
        private String sponsorUid;

        @Schema(description = "후원자 이름")
        private String sponsorName;

        @Schema(description = "후원자 프로필 이미지 URL")
        private String sponsorProfileUrl;

        @Schema(description = "후원자 팀멤버 UID (멤버인 경우)")
        private String sponsorMemberUid;

        @Schema(description = "후원 유형")
        private TeamSponsorship.SponsorshipType sponsorshipType;

        @Schema(description = "후원 금액")
        private Integer amount;

        @Schema(description = "총 후원 금액")
        private Integer totalAmount;

        @Schema(description = "후원 상태")
        private TeamSponsorship.SponsorshipStatus status;

        @Schema(description = "후원 메시지")
        private String message;

        @Schema(description = "후원 시작일")
        private LocalDateTime createdDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "팀 후원 요약")
    public static class TeamSponsorshipSummary {
        @Schema(description = "팀 UID")
        private String teamUid;

        @Schema(description = "팀 이름")
        private String teamName;

        @Schema(description = "팀 오너 수")
        private Integer ownerCount;

        @Schema(description = "정기 후원자 수")
        private Integer regularSponsorCount;

        @Schema(description = "1회 후원자 수")
        private Integer oneTimeSponsorCount;

        @Schema(description = "총 후원 금액")
        private Long totalSponsorshipAmount;
    }
}
