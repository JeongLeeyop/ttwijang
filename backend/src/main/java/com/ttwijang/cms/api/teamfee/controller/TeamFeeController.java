package com.ttwijang.cms.api.teamfee.controller;

import javax.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ttwijang.cms.api.teamfee.dto.TeamFeeDto;
import com.ttwijang.cms.api.teamfee.service.TeamFeeBillingService;
import com.ttwijang.cms.oauth.SinghaUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "TeamFee", description = "팀 월 회비 정기결제(카드 자동이체) API")
@RestController
@RequestMapping("/api/team-fee")
@RequiredArgsConstructor
public class TeamFeeController {

    private final TeamFeeBillingService teamFeeBillingService;

    @Operation(summary = "정기결제 카드 등록 준비 (customerKey 발급)", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/billing/prepare")
    public ResponseEntity<TeamFeeDto.PrepareResponse> prepareBillingAuth(
            @Valid @RequestBody TeamFeeDto.PrepareRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(
                teamFeeBillingService.prepareBillingAuth(request.getTeamUid(), userDetails.getUser().getUid()));
    }

    @Operation(summary = "정기결제 카드 등록 확정 — 빌링키 발급 + 첫 달 청구 + 팀 가입 신청", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/billing/confirm")
    public ResponseEntity<TeamFeeDto.ConfirmResponse> confirmBillingAuth(
            @Valid @RequestBody TeamFeeDto.ConfirmRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(
                teamFeeBillingService.confirmBillingAuth(request, userDetails.getUser().getUid()));
    }
}
