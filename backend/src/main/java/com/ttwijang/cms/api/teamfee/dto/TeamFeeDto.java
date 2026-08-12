package com.ttwijang.cms.api.teamfee.dto;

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
    @Schema(description = "정기결제 카드 등록 준비 요청")
    public static class PrepareRequest {
        @NotBlank(message = "팀 UID는 필수입니다")
        private String teamUid;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정기결제 카드 등록 준비 응답 — 프론트에서 Toss SDK requestBillingAuth 호출에 사용")
    public static class PrepareResponse {
        private String customerKey;
        private String teamUid;
        private String teamName;
        private Integer monthlyFee;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정기결제 카드 등록 확정 요청 — Toss 리다이렉트 콜백 파라미터")
    public static class ConfirmRequest {
        @NotBlank(message = "authKey는 필수입니다")
        private String authKey;
        @NotBlank(message = "customerKey는 필수입니다")
        private String customerKey;
        @NotBlank(message = "팀 UID는 필수입니다")
        private String teamUid;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "정기결제 카드 등록 확정 응답")
    public static class ConfirmResponse {
        private String subscriptionUid;
        private String teamMemberUid;
        private Integer amount;
    }
}
