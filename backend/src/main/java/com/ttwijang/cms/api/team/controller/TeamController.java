package com.ttwijang.cms.api.team.controller;

import java.util.List;

import javax.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.ttwijang.cms.api.attached_file.service.AttachedFileService;
import com.ttwijang.cms.api.team.dto.TeamDto;
import com.ttwijang.cms.api.team.dto.TeamMemberDto;
import com.ttwijang.cms.api.team.service.TeamService;
import com.ttwijang.cms.api.region.service.RegionCodeService;
import com.ttwijang.cms.entity.AttachedFile;
import com.ttwijang.cms.oauth.SinghaUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "Team", description = "팀 관리 API")
@RestController
@RequestMapping("/api/team")
@RequiredArgsConstructor
public class TeamController {

    private final TeamService teamService;
    private final RegionCodeService regionCodeService;
    private final com.ttwijang.cms.api.attached_file.service.AttachedFileService attachedFileService;

    @Operation(summary = "팀 생성", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping
    public ResponseEntity<TeamDto.DetailResponse> createTeam(
            @Valid @RequestBody TeamDto.CreateRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.createTeam(request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "팀 상세 조회")
    @GetMapping("/{uid}")
    public ResponseEntity<TeamDto.DetailResponse> getTeamDetail(
            @Parameter(description = "팀 UID") @PathVariable String uid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.getTeamDetail(uid, viewerUid(userDetails)));
    }

    @Operation(summary = "팀 코드로 조회")
    @GetMapping("/code/{teamCode}")
    public ResponseEntity<TeamDto.DetailResponse> getTeamByCode(
            @Parameter(description = "팀 코드") @PathVariable String teamCode,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.getTeamByCode(teamCode, viewerUid(userDetails)));
    }

    /** 비로그인 조회 허용 — 계좌·초대 코드는 운영자에게만 내려간다(TeamService.toDetailResponse) */
    private static String viewerUid(SinghaUser userDetails) {
        return userDetails != null && userDetails.getUser() != null ? userDetails.getUser().getUid() : null;
    }

    @Operation(summary = "팀 목록 조회")
    @GetMapping
    public ResponseEntity<Page<TeamDto.ListResponse>> getTeamList(
            @RequestParam(required = false) String regionCode,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) String regionSido,
            @RequestParam(required = false) String regionSigungu,
            @RequestParam(required = false) Boolean recruiting,
            @PageableDefault(direction = Direction.DESC, sort = "createdDate") Pageable pageable) {
        // regionCode가 제공되면 코드로부터 시/군/구 이름을 조회하여 필터링 (도 필터 없이)
        if (regionCode != null && !regionCode.isEmpty()) {
            String sigunguName = regionCodeService.resolveRegionName(regionCode);
            return ResponseEntity.ok(teamService.getTeamListBySigungu(sigunguName, recruiting, pageable));
        }
        String effectiveRegion = region;
        if (regionSido != null && regionSigungu != null) {
            effectiveRegion = regionSido + " " + regionSigungu;
        }
        return ResponseEntity.ok(teamService.getTeamList(effectiveRegion, recruiting, pageable));
    }

    @Operation(summary = "팀 수정", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/{uid}")
    public ResponseEntity<TeamDto.DetailResponse> updateTeam(
            @PathVariable String uid,
            @Valid @RequestBody TeamDto.UpdateRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.updateTeam(uid, request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "팀 가입 신청", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/join")
    public ResponseEntity<TeamMemberDto.Response> joinTeam(
            @Valid @RequestBody TeamMemberDto.JoinRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.joinTeam(request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "초대 코드로 팀 가입", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/join/code/{teamCode}")
    public ResponseEntity<TeamMemberDto.Response> joinTeamByCode(
            @PathVariable String teamCode,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.joinTeamByCode(teamCode, userDetails.getUser().getUid()));
    }

    @Operation(summary = "초대 링크 코드로 팀 조회")
    @GetMapping("/by-invite/{inviteCode}")
    public ResponseEntity<TeamDto.DetailResponse> getTeamByInviteCode(
            @PathVariable String inviteCode) {
        return ResponseEntity.ok(teamService.getTeamByInviteCode(inviteCode));
    }

    @Operation(summary = "초대 링크 코드로 즉시 팀 가입", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/join/invite/{inviteCode}")
    public ResponseEntity<TeamMemberDto.Response> joinTeamByInviteCode(
            @PathVariable String inviteCode,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.joinTeamByInviteCode(inviteCode, userDetails.getUser().getUid()));
    }

    @Operation(summary = "가입 신청 처리", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/join/process")
    public ResponseEntity<TeamMemberDto.Response> processJoinRequest(
            @Valid @RequestBody TeamMemberDto.ProcessRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.processJoinRequest(request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "팀원 목록 조회")
    @GetMapping("/{teamUid}/members")
    public ResponseEntity<List<TeamMemberDto.Response>> getTeamMembers(
            @PathVariable String teamUid) {
        return ResponseEntity.ok(teamService.getTeamMembers(teamUid));
    }

    @Operation(summary = "가입 신청 목록 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/{teamUid}/pending")
    public ResponseEntity<List<TeamMemberDto.Response>> getPendingRequests(
            @PathVariable String teamUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.getPendingRequests(teamUid, userDetails.getUser().getUid()));
    }

    @Operation(summary = "팀 코드 사용 가능 여부 확인")
    @GetMapping("/check-code/{teamCode}")
    public ResponseEntity<Boolean> checkTeamCode(@PathVariable String teamCode) {
        return ResponseEntity.ok(teamService.checkTeamCodeAvailable(teamCode));
    }

    @Operation(summary = "랜덤 팀 코드 생성")
    @GetMapping("/generate-code")
    public ResponseEntity<String> generateTeamCode() {
        return ResponseEntity.ok(teamService.generateTeamCode());
    }

    @Operation(summary = "팀 가입/생성 가능 여부 확인 (BR-01, BR-02)", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/membership-status")
    public ResponseEntity<TeamDto.MembershipStatus> checkMembershipStatus(
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.checkMembershipStatus(userDetails.getUser().getUid()));
    }

    @Operation(summary = "팀 검색 (이름으로 검색)")
    @GetMapping("/search")
    public ResponseEntity<List<TeamDto.ListResponse>> searchTeams(
            @RequestParam(required = true) String keyword) {
        return ResponseEntity.ok(teamService.searchTeams(keyword));
    }

    @Operation(summary = "내 소속 팀 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/my")
    public ResponseEntity<TeamDto.DetailResponse> getMyTeam(
            @AuthenticationPrincipal SinghaUser userDetails) {
        TeamDto.DetailResponse myTeam = teamService.getMyTeam(userDetails.getUser().getUid());
        return ResponseEntity.ok(myTeam);
    }

    @Operation(summary = "내 팀 신청/소속 현황 조회 (신청내역 '팀' 탭)", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/my/application-status")
    public ResponseEntity<TeamDto.MyApplicationStatusResponse> getMyApplicationStatus(
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.getMyApplicationStatus(userDetails.getUser().getUid()));
    }

    @Operation(summary = "내 가입 대기 정보 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/my/pending")
    public ResponseEntity<TeamDto.PendingInfoResponse> getMyPendingInfo(
            @AuthenticationPrincipal SinghaUser userDetails) {
        TeamDto.PendingInfoResponse pendingInfo = teamService.getMyPendingInfo(userDetails.getUser().getUid());
        return ResponseEntity.ok(pendingInfo);
    }

    @Operation(summary = "가입 신청 취소", security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/my/pending")
    public ResponseEntity<Void> cancelJoinRequest(
            @AuthenticationPrincipal SinghaUser userDetails) {
        teamService.cancelJoinRequest(userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "운영자 위임", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/{teamUid}/delegate/{newOwnerUid}")
    public ResponseEntity<Void> delegateOwner(
            @PathVariable String teamUid,
            @PathVariable String newOwnerUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        teamService.delegateOwner(teamUid, newOwnerUid, userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "팀 삭제 가능 여부 확인", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/{teamUid}/delete-eligibility")
    public ResponseEntity<TeamDto.DeleteEligibility> checkDeleteEligibility(@PathVariable String teamUid) {
        return ResponseEntity.ok(teamService.checkDeleteEligibility(teamUid));
    }

    @Operation(summary = "팀 삭제 요청 (운영자)", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/{teamUid}/delete-request")
    public ResponseEntity<Void> requestDeleteTeam(
            @PathVariable String teamUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        teamService.requestDeleteTeam(teamUid, userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "삭제 요청 팀 목록 조회 (관리자)", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ROLE_ADMIN')")
    @GetMapping("/delete-requests")
    public ResponseEntity<List<TeamDto.DetailResponse>> getDeleteRequestedTeams() {
        return ResponseEntity.ok(teamService.getDeleteRequestedTeams());
    }

    @Operation(summary = "팀 삭제 승인 (관리자)", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ROLE_ADMIN')")
    @PostMapping("/{teamUid}/delete-approve")
    public ResponseEntity<Void> approveDeleteTeam(@PathVariable String teamUid) {
        teamService.approveDeleteTeam(teamUid);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "팀 삭제 거절 (관리자)", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ROLE_ADMIN')")
    @PostMapping("/{teamUid}/delete-reject")
    public ResponseEntity<Void> rejectDeleteTeam(@PathVariable String teamUid) {
        teamService.rejectDeleteTeam(teamUid);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "팀 탈퇴 신청 (팀원)", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/{teamUid}/leave-request")
    public ResponseEntity<Void> requestLeaveTeam(
            @PathVariable String teamUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        teamService.requestLeaveTeam(teamUid, userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "탈퇴 신청 목록 조회 (운영자)", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/{teamUid}/leave-pending")
    public ResponseEntity<List<TeamMemberDto.Response>> getPendingLeaveRequests(
            @PathVariable String teamUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.getPendingLeaveRequests(teamUid, userDetails.getUser().getUid()));
    }

    @Operation(summary = "탈퇴 신청 처리 (운영자)", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/leave-request/process")
    public ResponseEntity<Void> processLeaveRequest(
            @Valid @RequestBody TeamMemberDto.ProcessRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        teamService.processLeaveRequest(request.getMemberUid(), request.getApproved(), userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "팀원 강제 탈퇴 (운영자)", security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/{teamUid}/members/{userUid}")
    public ResponseEntity<Void> kickMember(
            @PathVariable String teamUid,
            @PathVariable String userUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        teamService.kickMember(teamUid, userUid, userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "회원 모집 설정 저장", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/{teamUid}/recruitment")
    public ResponseEntity<TeamDto.DetailResponse> saveRecruitment(
            @PathVariable String teamUid,
            @Valid @RequestBody TeamDto.RecruitmentRequest request,
            @AuthenticationPrincipal SinghaUser userDetails) {
        return ResponseEntity.ok(teamService.saveRecruitment(teamUid, request, userDetails.getUser().getUid()));
    }

    @Operation(summary = "회원 모집 중인 팀 목록 조회")
    @GetMapping("/recruiting")
    public ResponseEntity<Page<TeamDto.RecruitmentListResponse>> getRecruitingTeams(
            @RequestParam(required = false) String regionCode,
            @RequestParam(required = false) String regionSido,
            @RequestParam(required = false) String regionSigungu,
            @RequestParam(required = false) Integer genderType,
            @RequestParam(required = false) Integer ageGroups,
            @RequestParam(required = false) Integer activeDays,
            @RequestParam(required = false) Integer activeTimeSlots,
            @RequestParam(required = false) String featureTag,
            @PageableDefault(direction = Direction.DESC, sort = "createdDate") Pageable pageable) {
        // regionCode가 제공되면 시/군/구 이름으로 변환하여 필터링
        String effectiveSigungu = regionSigungu;
        if (regionCode != null && !regionCode.isEmpty()) {
            effectiveSigungu = regionCodeService.resolveRegionName(regionCode);
        }
        return ResponseEntity.ok(teamService.getRecruitingTeams(
                regionSido, effectiveSigungu, genderType, ageGroups,
                activeDays, activeTimeSlots, featureTag, pageable));
    }

    @Operation(summary = "회원 모집 종료", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/{teamUid}/recruitment/stop")
    public ResponseEntity<Void> stopRecruitment(
            @PathVariable String teamUid,
            @AuthenticationPrincipal SinghaUser userDetails) {
        teamService.stopRecruitment(teamUid, userDetails.getUser().getUid());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "팀 대시보드 조회 (매치/리그 전적, 매너 점수)")
    @GetMapping("/{teamUid}/dashboard")
    public ResponseEntity<TeamDto.DashboardResponse> getTeamDashboard(
            @PathVariable String teamUid) {
        return ResponseEntity.ok(teamService.getTeamDashboard(teamUid));
    }

    @Operation(summary = "팀 사진 업로드", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/upload")
    public ResponseEntity<com.ttwijang.cms.entity.AttachedFile> uploadTeamPhoto(
            org.springframework.web.multipart.MultipartFile file) {
        return ResponseEntity.ok(attachedFileService.save(file, "team"));
    }
}
