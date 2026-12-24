package com.ttwijang.cms.api.settlement.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ttwijang.cms.api.settlement.dto.SettlementDto;
import com.ttwijang.cms.api.settlement.service.SettlementPayoutService;
import com.ttwijang.cms.oauth.SinghaUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 팀 운영자가 앱(팀 설정 > 지급 계좌)에서 본인 명의 계좌를 정산 지급 계좌로 등록한다.
 * 관리자용 /api/admin/settlement/payout-account 와 같은 저장 로직(이니시스 서브몰 등록)을 쓰고, 운영자 본인 확인만 추가된다.
 */
@RestController
@RequestMapping("/api/team/{teamUid}/payout-account")
@RequiredArgsConstructor
@Tag(name = "Team Payout Account", description = "팀 운영자 지급 계좌 등록")
public class TeamPayoutAccountController {

    private final SettlementPayoutService payoutService;

    @GetMapping
    @Operation(summary = "내 팀 지급 계좌 조회 (운영자 본인)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<SettlementDto.PayoutAccountResponse> get(
            @PathVariable String teamUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(payoutService.getOwnerPayoutAccount(teamUid, userDetails.getUser().getUid()));
    }

    @PutMapping
    @Operation(summary = "내 팀 지급 계좌 등록/수정 + 이니시스 서브몰 등록 (운영자 본인 명의만)",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<SettlementDto.PayoutAccountResponse> save(
            @PathVariable String teamUid,
            @RequestBody SettlementDto.PayoutAccountRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(payoutService.saveOwnerPayoutAccount(teamUid, userDetails.getUser().getUid(), request));
    }
}
