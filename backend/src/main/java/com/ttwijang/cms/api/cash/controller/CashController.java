package com.ttwijang.cms.api.cash.controller;

import java.time.LocalDateTime;
import java.util.List;

import javax.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ttwijang.cms.api.cash.dto.CashDto;
import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.oauth.SinghaUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "Cash", description = "캐시/지갑 관리 API")
@RestController
@RequestMapping("/api/cash")
@RequiredArgsConstructor
public class CashController {

    private final CashService cashService;

    @Operation(summary = "내 지갑 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/wallet")
    public ResponseEntity<CashDto.WalletResponse> getWallet(
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(cashService.getOrCreateWallet(userDetails.getUser().getUid()));
    }

    // ⚠️ 캐시 충전(POST /charge)·사용(POST /use) API는 두지 않는다(2026-11-30 삭제).
    //  - 충전은 이니시스 결제 승인 콜백(InicisPaymentServiceImpl) 안에서만 일어나야 한다. 클라이언트가 금액·결제키를
    //    직접 보내 충전할 수 있으면 결제 없이 캐시가 생기고, 그 캐시가 광고비·가입비 정산으로 실제 현금이 되어 나간다.
    //  - 사용은 매치·가입비·광고 등 각 서비스가 금액과 referenceType을 서버에서 정해 CashService.use()를 호출한다.
    //    클라이언트가 referenceType을 정할 수 있으면 1원으로 가입비 납부 처리·임의 팀 정산 귀속이 가능했다.

    @Operation(summary = "캐시 충전 환불 신청", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/refund")
    public ResponseEntity<List<CashDto.TransactionResponse>> refund(
            @Valid @RequestBody CashDto.RefundRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(cashService.refundCharge(request.getTransactionUids(), userDetails.getUser().getUid()));
    }

    @Operation(summary = "거래 내역 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/transactions")
    public ResponseEntity<Page<CashDto.TransactionResponse>> getTransactions(
            @AuthenticationPrincipal SinghaUser userDetails,
            @PageableDefault(direction = Direction.DESC, sort = "createdDate") Pageable pageable) {
        return ResponseEntity.ok(cashService.getTransactions(userDetails.getUser().getUid(), pageable));
    }

    @Operation(summary = "기간별 거래 내역 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/transactions/range")
    public ResponseEntity<Page<CashDto.TransactionResponse>> getTransactionsByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @AuthenticationPrincipal SinghaUser userDetails,
            @PageableDefault(direction = Direction.DESC, sort = "createdDate") Pageable pageable) {
        return ResponseEntity.ok(cashService.getTransactionsByDateRange(userDetails.getUser().getUid(), startDate, endDate, pageable));
    }

    @Operation(summary = "팀 후원하기", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/sponsorship")
    public ResponseEntity<CashDto.SponsorshipResponse> sponsorTeam(
            @Valid @RequestBody CashDto.SponsorshipRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(cashService.sponsorTeam(request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "팀 후원 목록 조회")
    @GetMapping("/sponsorship/team/{teamUid}")
    public ResponseEntity<List<CashDto.SponsorshipResponse>> getTeamSponsorships(
            @PathVariable String teamUid) {
        return ResponseEntity.ok(cashService.getTeamSponsorships(teamUid));
    }

    @Operation(summary = "내 후원 목록 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/sponsorship/my")
    public ResponseEntity<List<CashDto.SponsorshipResponse>> getMySponsorships(
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(cashService.getMySponsorships(userDetails.getUser().getUid()));
    }

    @Operation(summary = "팀 후원 요약 조회")
    @GetMapping("/sponsorship/team/{teamUid}/summary")
    public ResponseEntity<CashDto.TeamSponsorshipSummary> getTeamSponsorshipSummary(
            @PathVariable String teamUid) {
        return ResponseEntity.ok(cashService.getTeamSponsorshipSummary(teamUid));
    }
}
