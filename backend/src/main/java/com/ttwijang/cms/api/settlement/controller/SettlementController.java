package com.ttwijang.cms.api.settlement.controller;

import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.ttwijang.cms.api.settlement.dto.SettlementDto;
import com.ttwijang.cms.api.settlement.service.SettlementPayoutService;
import com.ttwijang.cms.api.settlement.service.SettlementService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/settlement")
// URL 규칙(ResourceServerConfig)에 더해 이중 방어 — 보안 설정이 바뀌어도 정산 API가 열리지 않게(2026-12-04)
@PreAuthorize("hasRole('ROLE_ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Settlement", description = "정산 관리 API")
public class SettlementController {

    private final SettlementService settlementService;
    private final SettlementPayoutService payoutService;

    // ─── 설정 ───────────────────────────────────────

    @GetMapping("/config")
    @Operation(summary = "정산 설정 조회")
    public ResponseEntity<SettlementDto.ConfigResponse> getConfig() {
        return ResponseEntity.ok(settlementService.getConfig());
    }

    @PutMapping("/config")
    @Operation(summary = "정산 설정 수정 (N일, 자동 생성/지급, 안내문)")
    public ResponseEntity<SettlementDto.ConfigResponse> updateConfig(
            @RequestBody SettlementDto.ConfigUpdateRequest request) {
        return ResponseEntity.ok(settlementService.updateConfig(request));
    }

    // ─── 월별 집계 ──────────────────────────────────

    @GetMapping("/monthly")
    @Operation(summary = "월별 팀별 정산 집계", description = "period: YYYY-MM 형식")
    public ResponseEntity<List<SettlementDto.MonthlySummary>> getMonthlySummary(
            @RequestParam String period) {
        return ResponseEntity.ok(settlementService.getMonthlySummary(period));
    }

    @GetMapping("/monthly/{teamUid}/items")
    @Operation(summary = "월별 특정 팀 건별 내역 (모달용)")
    public ResponseEntity<List<SettlementDto.ItemResponse>> getModalItems(
            @PathVariable String teamUid,
            @RequestParam String period) {
        return ResponseEntity.ok(settlementService.getModalItems(teamUid, period));
    }

    // ─── 건별 내역 탭 ────────────────────────────────

    @GetMapping("/items")
    @Operation(summary = "건별 거래 내역 조회 (탭)",
            description = "itemType: MATCH | MONTHLY_FEE | JOIN_FEE | SPONSORSHIP (생략 시 전체), "
                    + "orderBy: DATE_DESC(기본) | DATE_ASC | AMOUNT_DESC | AMOUNT_ASC")
    public ResponseEntity<Page<SettlementDto.ItemResponse>> getDetailItems(
            @RequestParam(required = false) String teamName,
            @RequestParam String startDate,
            @RequestParam String endDate,
            @RequestParam(required = false) String itemType,
            @RequestParam(required = false) String orderBy,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(settlementService.getDetailItems(
                teamName, startDate, endDate, itemType, orderBy, pageable));
    }

    @GetMapping("/items/stats")
    @Operation(summary = "건별 내역 구분별 통계 (매치 참가비 · 월 회비 · 가입비)")
    public ResponseEntity<List<SettlementDto.ItemStat>> getItemStats(
            @RequestParam(required = false) String teamName,
            @RequestParam String startDate,
            @RequestParam String endDate) {
        return ResponseEntity.ok(settlementService.getItemStats(teamName, startDate, endDate));
    }

    // ─── 정산서 생성 / 취소 / 수동 완료 ──────────────

    @PostMapping
    @Operation(summary = "정산서 생성 (PENDING) — 금액은 원장(settlement_item) 합계로 확정")
    public ResponseEntity<SettlementDto.HistoryResponse> createSettlement(
            @RequestBody SettlementDto.CreateRequest request) {
        return ResponseEntity.ok(settlementService.createSettlement(request));
    }

    @PostMapping("/batch")
    @Operation(summary = "월 정산서 일괄 생성 (+ 선택: 이니시스 지급 요청)",
            description = "period: YYYY-MM, requestPayout: true면 서브몰 등록 팀은 바로 지급 요청")
    public ResponseEntity<SettlementDto.BatchResult> runMonthlyBatch(
            @RequestParam String period,
            @RequestParam(defaultValue = "false") boolean requestPayout) {
        return ResponseEntity.ok(settlementService.runMonthlyBatch(period, requestPayout));
    }

    @DeleteMapping("/{uid}")
    @Operation(summary = "정산서 취소 (대기/실패만) — 담긴 건은 다음 정산서로 이월")
    public ResponseEntity<Void> cancelSettlement(@PathVariable String uid) {
        settlementService.cancelSettlement(uid);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/{uid}/complete")
    @Operation(summary = "수동 이체 완료 처리 (관리자가 은행에서 직접 이체한 경우)")
    public ResponseEntity<SettlementDto.HistoryResponse> completeSettlement(
            @PathVariable String uid,
            @RequestBody SettlementDto.CompleteRequest request) {
        return ResponseEntity.ok(settlementService.completeSettlement(uid, request));
    }

    // ─── 이니시스 지급대행 ───────────────────────────

    @PostMapping("/{uid}/payout")
    @Operation(summary = "이니시스 지급 요청", description = "payoutDate: yyyy-MM-dd (생략 시 다음 평일, 익일지급)")
    public ResponseEntity<SettlementDto.HistoryResponse> requestPayout(
            @PathVariable String uid,
            @RequestBody(required = false) SettlementDto.PayoutRequest request) {
        SettlementDto.PayoutRequest r = request != null ? request : new SettlementDto.PayoutRequest();
        return ResponseEntity.ok(payoutService.requestPayout(uid, r.getPayoutDate(), r.getAdminNote()));
    }

    @PostMapping("/{uid}/payout/cancel")
    @Operation(summary = "이니시스 지급 요청 취소 (지급일 전)")
    public ResponseEntity<SettlementDto.HistoryResponse> cancelPayout(@PathVariable String uid) {
        return ResponseEntity.ok(payoutService.cancelPayout(uid));
    }

    @PostMapping("/{uid}/payout/mark-failed")
    @Operation(summary = "응답 불명 지급을 실패로 전환 (재요청 가능하게)",
            description = "force=true는 이니시스에 미접수를 직접 확인한 경우에만")
    public ResponseEntity<SettlementDto.HistoryResponse> markRequestFailed(
            @PathVariable String uid,
            @RequestParam(defaultValue = "false") boolean force,
            @RequestBody(required = false) SettlementDto.CompleteRequest request) {
        return ResponseEntity.ok(payoutService.markRequestFailed(uid,
                request != null ? request.getAdminNote() : null, force));
    }

    @PostMapping("/payout/sync")
    @Operation(summary = "이니시스 송금결과 동기화 (완료/실패 반영)")
    public ResponseEntity<SettlementDto.SyncResult> syncPayoutResults() {
        return ResponseEntity.ok(payoutService.syncPayoutResults());
    }

    @GetMapping("/payout/balance")
    @Operation(summary = "이니시스 지급대행 잔액 조회")
    public ResponseEntity<Map<String, Object>> getBalance() {
        return ResponseEntity.ok(payoutService.getBalance());
    }

    @GetMapping("/payout-account/{teamUid}")
    @Operation(summary = "팀 지급 계좌(서브몰) 조회 — 미등록이면 팀/운영자 정보로 채운 기본값")
    public ResponseEntity<SettlementDto.PayoutAccountResponse> getPayoutAccount(@PathVariable String teamUid) {
        return ResponseEntity.ok(payoutService.getPayoutAccount(teamUid));
    }

    @PutMapping("/payout-account/{teamUid}")
    @Operation(summary = "팀 지급 계좌 저장 + 이니시스 서브몰 등록/수정")
    public ResponseEntity<SettlementDto.PayoutAccountResponse> savePayoutAccount(
            @PathVariable String teamUid,
            @RequestBody SettlementDto.PayoutAccountRequest request) {
        return ResponseEntity.ok(payoutService.savePayoutAccount(teamUid, request));
    }

    @GetMapping("/payout-account/{teamUid}/aml")
    @Operation(summary = "서브몰 AML 상태 조회")
    public ResponseEntity<Map<String, Object>> getAmlStatus(@PathVariable String teamUid) {
        return ResponseEntity.ok(payoutService.getAmlStatus(teamUid));
    }

    // ─── 이력 ───────────────────────────────────────

    @GetMapping("/history")
    @Operation(summary = "정산서 이력 조회 (전체 상태)")
    public ResponseEntity<Page<SettlementDto.HistoryResponse>> getHistory(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(settlementService.getHistory(pageable));
    }
}
