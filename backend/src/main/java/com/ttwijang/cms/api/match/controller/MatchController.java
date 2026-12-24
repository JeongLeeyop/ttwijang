package com.ttwijang.cms.api.match.controller;

import java.time.LocalDate;

import javax.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ttwijang.cms.api.match.dto.MatchDto;
import com.ttwijang.cms.api.match.service.MatchService;
import com.ttwijang.cms.api.region.service.RegionCodeService;
import com.ttwijang.cms.entity.FutsalMatch;
import com.ttwijang.cms.oauth.SinghaUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "Match", description = "매치 관리 API")
@RestController
@RequestMapping("/api/match")
@RequiredArgsConstructor
public class MatchController {

    private final MatchService matchService;
    private final RegionCodeService regionCodeService;

    @Operation(summary = "내 매치 신청 내역 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/my")
    public ResponseEntity<java.util.List<MatchDto.MyApplicationResponse>> getMyApplications(
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(matchService.getMyApplications(userDetails.getUser().getUid()));
    }

    @Operation(summary = "매치 생성", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping
    public ResponseEntity<MatchDto.DetailResponse> createMatch(
            @Valid @RequestBody MatchDto.CreateRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(matchService.createMatch(request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "매치 상세 조회")
    @GetMapping("/{uid}")
    public ResponseEntity<MatchDto.DetailResponse> getMatchDetail(
            @Parameter(description = "매치 UID") @PathVariable String uid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        String userUid = userDetails != null ? userDetails.getUser().getUid() : null;
        return ResponseEntity.ok(matchService.getMatchDetail(uid, userUid));
    }

    @Operation(summary = "매치 목록 조회")
    @GetMapping
    public ResponseEntity<Page<MatchDto.ListResponse>> getMatchList(
            @RequestParam(required = false) String regionCode,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) String regionSido,
            @RequestParam(required = false) String regionSigungu,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) FutsalMatch.FutsalMatchStatus status,
            @PageableDefault(direction = Direction.ASC, sort = "matchDate") Pageable pageable) {
        // regionCode가 제공되면 코드로부터 시/군/구 이름을 조회하여 필터링 (도 필터 없이)
        if (regionCode != null && !regionCode.isEmpty()) {
            String sigunguName = regionCodeService.resolveRegionName(regionCode);
            return ResponseEntity.ok(matchService.getMatchListBySigungu(sigunguName, date, status, pageable));
        }
        // regionSido/regionSigungu가 있으면 우선 사용
        String effectiveRegion = region;
        if (regionSido != null && regionSigungu != null) {
            effectiveRegion = regionSido + " " + regionSigungu;
        }
        return ResponseEntity.ok(matchService.getMatchList(effectiveRegion, date, status, pageable));
    }

    @Operation(summary = "날짜 범위별 매치 조회 (캘린더용)")
    @GetMapping("/calendar")
    public ResponseEntity<Page<MatchDto.ListResponse>> getMatchesByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String regionCode,
            @RequestParam(required = false) String regionSido,
            @RequestParam(required = false) String regionSigungu,
            @PageableDefault(direction = Direction.ASC, sort = "matchDate") Pageable pageable) {
        // regionCode가 제공되면 코드로부터 시/군/구 이름을 조회하여 필터링 (도 필터 없이)
        if (regionCode != null && !regionCode.isEmpty()) {
            String sigunguName = regionCodeService.resolveRegionName(regionCode);
            return ResponseEntity.ok(matchService.getMatchesByDateRangeBySigungu(startDate, endDate, sigunguName, pageable));
        }
        String effectiveRegion = null;
        if (regionSido != null && regionSigungu != null) {
            effectiveRegion = regionSido + " " + regionSigungu;
        }
        return ResponseEntity.ok(matchService.getMatchesByDateRange(startDate, endDate, effectiveRegion, pageable));
    }

    @Operation(summary = "팀별 매치 조회 (BR-06: 소속 팀 매치)")
    @GetMapping("/team/{teamUid}")
    public ResponseEntity<Page<MatchDto.ListResponse>> getMatchesByTeam(
            @PathVariable String teamUid,
            @RequestParam(required = false) FutsalMatch.MatchType matchType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @PageableDefault(size = 100, direction = Direction.ASC, sort = "matchDate") Pageable pageable) {
        if (startDate != null && endDate != null) {
            return ResponseEntity.ok(matchService.getMatchesByTeamAndDateRange(teamUid, startDate, endDate, pageable));
        }
        if (matchType != null) {
            return ResponseEntity.ok(matchService.getMatchesByTeamAndType(teamUid, matchType, pageable));
        }
        return ResponseEntity.ok(matchService.getMatchesByTeam(teamUid, pageable));
    }

    @Operation(summary = "매치 신청", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/apply")
    public ResponseEntity<MatchDto.DetailResponse> applyMatch(
            @Valid @RequestBody MatchDto.ApplyRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(matchService.applyMatch(request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "매치 취소", security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/{matchUid}")
    public ResponseEntity<Void> cancelMatch(
            @PathVariable String matchUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        matchService.cancelMatch(matchUid, userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "경기 종료 및 결과 입력", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/complete")
    public ResponseEntity<MatchDto.DetailResponse> completeMatch(
            @Valid @RequestBody MatchDto.CompleteMatchRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(matchService.completeMatch(request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "스코어 입력 권한 위임 (주최 팀 운영진 전용, 참석자 중 1명·게스트 제외)", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/{uid}/score-delegate")
    public ResponseEntity<MatchDto.DetailResponse> assignScoreDelegate(
            @PathVariable String uid,
            @RequestBody MatchDto.ScoreDelegateRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(matchService.assignScoreDelegate(uid, request.getDelegateUserUid(), userDetails.getUser().getUid()));
    }

    @Operation(summary = "스코어 입력·수정 (운영진 또는 위임받은 참석자, 경기 상태는 그대로)", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/{uid}/score")
    public ResponseEntity<MatchDto.DetailResponse> updateScore(
            @PathVariable String uid,
            @Valid @RequestBody MatchDto.ScoreRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(matchService.updateScore(uid, request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "매치 수정 (팀 OWNER 전용)", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/{uid}")
    public ResponseEntity<MatchDto.DetailResponse> updateMatch(
            @PathVariable String uid,
            @Valid @RequestBody MatchDto.UpdateRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(matchService.updateMatch(uid, request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "내 매치 신청 취소", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/{matchUid}/cancel-application")
    public ResponseEntity<Void> cancelMyApplication(
            @PathVariable String matchUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        matchService.cancelMyApplication(matchUid, userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "매치 설정 조회")
    @GetMapping("/config")
    public ResponseEntity<MatchDto.ConfigResponse> getMatchConfig() {
        return ResponseEntity.ok(matchService.getMatchConfig());
    }

    @Operation(summary = "[관리자] 매치 설정 수정", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ROLE_ADMIN')")
    @PutMapping("/admin/config")
    public ResponseEntity<MatchDto.ConfigResponse> updateMatchConfig(
            @Valid @RequestBody MatchDto.ConfigUpdateRequest request) {
        return ResponseEntity.ok(matchService.updateMatchConfig(request));
    }
}
