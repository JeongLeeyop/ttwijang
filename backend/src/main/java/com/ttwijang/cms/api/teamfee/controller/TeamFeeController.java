package com.ttwijang.cms.api.teamfee.controller;

import java.nio.charset.StandardCharsets;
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
        TeamFeeDto.BillingReturnResult result = teamFeeBillingService.handleBillingReturn(params);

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

    @Operation(summary = "팀 가입비 결제 준비 — 이니시스 일반결제창(PRO) 호출 파라미터 반환. 금액은 서버가 팀 설정값으로 확정",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/join-fee/prepare")
    public ResponseEntity<Map<String, Object>> prepareJoinFee(
            @Valid @RequestBody TeamFeeDto.PrepareRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) throws Exception {
        return ResponseEntity.ok(
                teamJoinFeeService.prepareJoinFeePayment(request.getTeamUid(), userDetails.getUser().getUid()));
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

    private String uriEncode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
