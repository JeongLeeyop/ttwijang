package com.ttwijang.cms.api.settlement.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ttwijang.cms.api.settlement.dto.SettlementDto;
import com.ttwijang.cms.api.settlement.service.SettlementService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 비로그인 공개 API — 이용약관·서비스 안내 화면이 정산 수수료를 하드코딩하지 않고 현재 설정값을 보여주기 위함.
 * 관리자 정산 API(/api/admin/settlement/**)는 ROLE_ADMIN 전용이라 따로 둔다. 수수료 외 설정은 내보내지 않는다.
 */
@RestController
@RequestMapping("/api/settlement")
@RequiredArgsConstructor
@Tag(name = "Settlement Policy", description = "정산 수수료 안내 (공개)")
public class SettlementPolicyController {

    private final SettlementService settlementService;

    @GetMapping("/fee-policy")
    @Operation(summary = "현재 정산 수수료율·송금 수수료 조회 (비로그인 허용)")
    public ResponseEntity<SettlementDto.FeePolicyResponse> getFeePolicy() {
        SettlementDto.ConfigResponse config = settlementService.getConfig();
        return ResponseEntity.ok(SettlementDto.FeePolicyResponse.builder()
                .feeRate(config.getFeeRate())
                .transferFee(config.getTransferFee())
                .build());
    }
}
