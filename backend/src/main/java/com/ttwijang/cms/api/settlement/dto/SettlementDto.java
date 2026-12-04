package com.ttwijang.cms.api.settlement.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.ttwijang.cms.entity.Settlement;
import com.ttwijang.cms.entity.TeamPayoutAccount;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

public class SettlementDto {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "월별 팀 정산 집계")
    public static class MonthlySummary {
        private String teamUid;
        private String teamName;
        private String ownerUid;
        private String bankName;
        private String bankAccount;
        /** 원장 합계(수수료 떼기 전) */
        private Long grossAmount;
        /** 정산 수수료율(%) — 정산서가 있으면 그 스냅샷, 없으면 현재 설정 */
        private BigDecimal feeRate;
        private Long feeAmount;
        /** 송금 수수료(원) */
        private Long transferFee;
        /** 실지급액 = grossAmount − feeAmount − transferFee (정산서가 없으면 지금 만들 때의 예상값) */
        private Long totalAmount;
        private Long itemCount;
        // 구분별 금액/건수 (수수료 떼기 전)
        private Long matchAmount;
        private Long matchCount;
        private Long monthlyFeeAmount;
        private Long monthlyFeeCount;
        private Long joinFeeAmount;
        private Long joinFeeCount;
        /** 팀 광고비(후원) — 2026-11-01 이후 결제분부터 정산 */
        private Long sponsorshipAmount;
        private Long sponsorshipCount;
        private String period;
        private Boolean alreadySettled;
        private String settlementUid;
        /** 정산서 상태 — 정산서가 아직 없으면 null */
        private Settlement.SettlementStatus status;
        private String payoutDate;
        private String payoutResultCode;
        private String payoutResultMsg;
        /** 이니시스 서브몰 등록 상태 — 등록 정보가 없으면 null */
        private TeamPayoutAccount.RegisterStatus payoutAccountStatus;
        private String payoutBankCode;
        private String payoutAccountNo;
        private String payoutAccountHolder;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "건별 거래 내역")
    public static class ItemResponse {
        private String teamName;
        private String stadiumName;
        private String matchDate;
        private String userName;
        private Integer amount;
        private LocalDateTime createdDate;
        /** 구분 — MATCH(매치 참가비) | MONTHLY_FEE(월 회비) | JOIN_FEE(가입비) | SPONSORSHIP(광고비). SettlementRepository 참고 */
        private String itemType;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "건별 내역 구분별 통계")
    public static class ItemStat {
        private String itemType;
        private Long itemCount;
        private Long totalAmount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정산 생성 요청")
    public static class CreateRequest {
        private String teamUid;
        private String period; // "YYYY-MM"
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정산 완료 요청")
    public static class CompleteRequest {
        private String adminNote;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "이니시스 지급 요청")
    public static class PayoutRequest {
        /** 지급일자 yyyy-MM-dd (생략 시 다음 평일) */
        private String payoutDate;
        private String adminNote;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "월 정산서 일괄 생성 결과")
    public static class BatchResult {
        private String period;
        private Integer created;
        private Integer payoutRequested;
        private Integer payoutFailed;
        private Integer skipped;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "송금결과 동기화 결과")
    public static class SyncResult {
        private Integer checked;
        private Integer completed;
        private Integer failed;
        private Integer waiting;
        /** 지급일이 지났는데 송금결과가 없는 건(잔액 부족 등) — waiting에 포함 */
        private Integer overdue;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "팀 지급 계좌(이니시스 서브몰) 정보")
    public static class PayoutAccountResponse {
        private String teamUid;
        private String teamName;
        /** false면 아직 저장된 적 없음 — 아래 값은 팀/운영자 정보로 채운 기본값 */
        private Boolean saved;
        private String mallId;
        private String companyName;
        private String businessNo;
        private String bossName;
        private String accountHolder;
        private String bankCode;
        private String accountNo;
        private String phone;
        private String email;
        private String birthDate;
        private TeamPayoutAccount.RegisterStatus status;
        private String resultCode;
        private String resultMsg;
        private LocalDateTime registeredAt;
        /** 참고용 — 팀 운영자가 앱에 등록한 환불 계좌 */
        private String teamRefundBankName;
        private String teamRefundBankAccount;
        /** 앱(운영자 본인 등록)에서만 채움 — 운영자 프로필 실명. 예금주와 다르면 앱이 확인 창을 띄운다 */
        private String ownerName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "팀 지급 계좌 저장 + 이니시스 서브몰 등록 요청")
    public static class PayoutAccountRequest {
        private String companyName;
        private String businessNo;
        private String bossName;
        private String accountHolder;
        private String bankCode;
        private String accountNo;
        private String phone;
        private String email;
        /** yyyyMMdd 또는 yyyy-MM-dd */
        private String birthDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정산 설정")
    public static class ConfigResponse {
        private Integer settlementDays;
        private Boolean autoSettleEnabled;
        private Integer autoSettleDay;
        private Boolean autoPayoutEnabled;
        /** 정산 수수료율(%) */
        private BigDecimal feeRate;
        /** 송금 수수료(원, 정산서 1건당) */
        private Integer transferFee;
        private String description;
        /** 서버에 이니시스 지급대행 API KEY가 설정돼 있는지 */
        private Boolean payoutApiConfigured;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정산 설정 수정 요청")
    public static class ConfigUpdateRequest {
        private Integer settlementDays;
        private Boolean autoSettleEnabled;
        private Integer autoSettleDay;
        private Boolean autoPayoutEnabled;
        private BigDecimal feeRate;
        private Integer transferFee;
        private String description;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정산 이력 응답")
    public static class HistoryResponse {
        private String uid;
        private String teamUid;
        private String teamName;
        private String ownerUid;
        private String bankName;
        private String bankAccount;
        /** 원장 합계 — 수수료 도입 전 정산서는 totalAmount와 같음 */
        private Integer grossAmount;
        private BigDecimal feeRate;
        private Integer feeAmount;
        private Integer transferFee;
        /** 실지급액 */
        private Integer totalAmount;
        private Integer itemCount;
        private String period;
        private Settlement.SettlementStatus status;
        private LocalDateTime settledAt;
        private String adminNote;
        private LocalDateTime createdDate;
        private String payoutMethod;
        private String payoutMallId;
        private String payoutBankCode;
        private String payoutAccountNo;
        private String payoutAccountHolder;
        private String payoutDate;
        private String payoutRequestId;
        private LocalDateTime payoutRequestedAt;
        private String payoutResultCode;
        private String payoutResultMsg;

        public static HistoryResponse from(Settlement s) {
            return HistoryResponse.builder()
                    .uid(s.getUid())
                    .teamUid(s.getTeamUid())
                    .teamName(s.getTeamName())
                    .ownerUid(s.getOwnerUid())
                    .bankName(s.getBankName())
                    .bankAccount(s.getBankAccount())
                    .grossAmount(s.ledgerAmount())
                    .feeRate(s.getFeeRate())
                    .feeAmount(s.getFeeAmount() != null ? s.getFeeAmount() : 0)
                    .transferFee(s.getTransferFee() != null ? s.getTransferFee() : 0)
                    .totalAmount(s.getTotalAmount())
                    .itemCount(s.getItemCount())
                    .period(s.getPeriod())
                    .status(s.getStatus())
                    .settledAt(s.getSettledAt())
                    .adminNote(s.getAdminNote())
                    .createdDate(s.getCreatedDate())
                    .payoutMethod(s.getPayoutMethod())
                    .payoutMallId(s.getPayoutMallId())
                    .payoutBankCode(s.getPayoutBankCode())
                    .payoutAccountNo(s.getPayoutAccountNo())
                    .payoutAccountHolder(s.getPayoutAccountHolder())
                    .payoutDate(s.getPayoutDate())
                    .payoutRequestId(s.getPayoutRequestId())
                    .payoutRequestedAt(s.getPayoutRequestedAt())
                    .payoutResultCode(s.getPayoutResultCode())
                    .payoutResultMsg(s.getPayoutResultMsg())
                    .build();
        }
    }

    /** 공개 수수료 안내 — 이용약관·서비스 안내 화면용 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FeePolicyResponse {
        /** 정산 수수료율(%) */
        private BigDecimal feeRate;
        /** 송금 수수료(원, 정산 1회당) */
        private Integer transferFee;
    }
}
