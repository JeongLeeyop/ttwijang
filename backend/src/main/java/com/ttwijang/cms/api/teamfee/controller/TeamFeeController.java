package com.ttwijang.cms.api.teamfee.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import javax.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ttwijang.cms.api.teamfee.dto.TeamFeeDto;
import com.ttwijang.cms.api.teamfee.service.TeamFeeBillingService;
import com.ttwijang.cms.api.teamfee.service.TeamFeeReportService;
import com.ttwijang.cms.api.teamfee.service.TeamJoinFeeService;
import com.ttwijang.cms.oauth.SinghaUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "TeamFee", description = "팀 월 회비 정기결제(KG이니시스 이니라이트페이 빌링) API")
@RestController
@RequestMapping("/api/team-fee")
@RequiredArgsConstructor
public class TeamFeeController {

    private final TeamFeeBillingService teamFeeBillingService;
    private final TeamJoinFeeService teamJoinFeeService;
    private final TeamFeeReportService teamFeeReportService;

    @Value("${inicis.billing-result-url}")
    private String billingResultUrl;

    @Operation(summary = "정기결제(빌키 발급) 준비 — 이니시스 hidden form에 채워 제출할 필드 일체 반환",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/billing/prepare")
    public ResponseEntity<TeamFeeDto.PrepareResponse> prepareBillingAuth(
            @Valid @RequestBody TeamFeeDto.PrepareRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(
                teamFeeBillingService.prepareBillingAuth(request.getTeamUid(), userDetails.getUser().getUid()));
    }

    /**
     * 이니시스 이니라이트페이 returnUrl — 로그인 세션 없이 이니시스 서버가 직접 POST함(ResourceServerConfig에서 permitAll).
     * 처리 후 프론트 결과 페이지로 302 리다이렉트(성공/실패/금액을 쿼리로 전달).
     */
    @Operation(summary = "이니시스 빌키 발급 결과 수신(returnUrl)")
    @PostMapping("/billing/return")
    public ResponseEntity<Void> billingReturn(@RequestParam Map<String, String> params) {
        TeamFeeDto.BillingReturnResult result;
        try {
            result = teamFeeBillingService.handleBillingReturn(params);
        } catch (Exception e) {
            // 결제창에서 돌아온 브라우저가 오류 페이지에 갇히지 않게 결과 화면으로 보낸다(2026-12-04)
            org.slf4j.LoggerFactory.getLogger(TeamFeeController.class)
                    .error("[TeamFee] 빌키 등록 결과 처리 중 오류", e);
            result = TeamFeeDto.BillingReturnResult.builder()
                    .success(false).message("정기결제 등록 처리 중 오류가 발생했습니다. 고객센터로 문의해주세요.").build();
        }

        StringBuilder location = new StringBuilder(billingResultUrl)
                .append("?success=").append(result.isSuccess());
        if (result.getAmount() != null) {
            location.append("&amount=").append(result.getAmount());
        }
        if (result.getTeamName() != null) {
            location.append("&teamName=").append(uriEncode(result.getTeamName()));
        }
        if (result.getMessage() != null) {
            location.append("&message=").append(uriEncode(result.getMessage()));
        }

        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, location.toString())
                .build();
    }

    /**
     * 첫 달 청구 — 빌키 발급과 분리된 빌링승인 단계.
     * 매뉴얼이 "빌링키발급과 빌링승인 API를 반드시 분리하여 연동"하라고 요구해서 returnUrl에서
     * 떼어냈다. 결과 페이지(billingResult.vue)가 호출하며, 새로고침으로 여러 번 불려도
     * 이번 달 결제가 이미 있으면 재청구하지 않는다.
     */
    @Operation(summary = "정기결제 첫 달 청구 (빌키 발급 후 결과 페이지에서 호출)",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/billing/first-charge")
    public ResponseEntity<TeamFeeDto.BillingReturnResult> chargeFirstMonth(
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamFeeBillingService.chargeFirstMonth(userDetails.getUser().getUid()));
    }

    @Operation(summary = "팀 가입비 결제 — 보유 캐시에서 차감. 금액은 서버가 팀 설정값으로 확정",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/join-fee/pay")
    public ResponseEntity<Void> payJoinFee(
            @Valid @RequestBody TeamFeeDto.PrepareRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        teamJoinFeeService.payJoinFee(request.getTeamUid(), userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "내 정기결제 상태 조회 (마이페이지 정기결제 관리)", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/status")
    public ResponseEntity<TeamFeeDto.StatusResponse> getMyStatus(@AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamFeeBillingService.getMyStatus(userDetails.getUser().getUid()));
    }

    @Operation(summary = "정기결제 해지", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/billing/cancel")
    public ResponseEntity<Void> cancelSubscription(@AuthenticationPrincipal SinghaUser userDetails) {
        teamFeeBillingService.cancelSubscription(userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "팀원별 회비 납부 현황 (운영자)", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/{teamUid}/members")
    public ResponseEntity<List<TeamFeeDto.MemberFeeStatus>> getMemberFeeStatus(
            @PathVariable String teamUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamFeeReportService.getMemberFeeStatus(teamUid, userDetails.getUser().getUid()));
    }

    @Operation(summary = "팀 월별 수입 조회 — 가입비·월 회비·매치 참가비, 정산 기준 (운영자)",
            security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/{teamUid}/monthly")
    public ResponseEntity<TeamFeeDto.MonthlyReport> getMonthlyReport(
            @PathVariable String teamUid,
            @RequestParam String period,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamFeeReportService.getMonthlyReport(teamUid, period, userDetails.getUser().getUid()));
    }

    private String uriEncode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
