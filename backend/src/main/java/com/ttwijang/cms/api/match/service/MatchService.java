package com.ttwijang.cms.api.match.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.match.dto.MatchDto;
import com.ttwijang.cms.api.match.repository.FutsalMatchRepository;
import com.ttwijang.cms.api.match.repository.MatchApplicationRepository;
import com.ttwijang.cms.api.match.repository.MatchConfigRepository;
import com.ttwijang.cms.api.cash.dto.CashDto;
import com.ttwijang.cms.api.cash.repository.CashTransactionRepository;
import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.guest.repository.GuestApplicationRepository;
import com.ttwijang.cms.api.guest.repository.GuestRecruitmentRepository;
import com.ttwijang.cms.api.guest.service.GuestService;
import com.ttwijang.cms.api.manner.repository.MannerRatingRepository;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.league.repository.LeagueTeamRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.FutsalMatch;
import com.ttwijang.cms.entity.LeagueTeam;
import com.ttwijang.cms.entity.GuestApplication;
import com.ttwijang.cms.entity.MatchApplication;
import com.ttwijang.cms.entity.MatchConfig;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamMember;
import com.ttwijang.cms.entity.User;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MatchService {

    private final FutsalMatchRepository matchRepository;
    private final MatchApplicationRepository matchApplicationRepository;
    private final MatchConfigRepository matchConfigRepository;
    private final TeamRepository teamRepository;
    private final UserRepository userRepository;
    private final CashService cashService;
    private final CashTransactionRepository cashTransactionRepository;
    private final GuestApplicationRepository guestApplicationRepository;
    private final GuestRecruitmentRepository guestRecruitmentRepository;
    private final GuestService guestService;
    private final NotificationService notificationService;
    private final TeamMemberRepository teamMemberRepository;
    private final MannerRatingRepository mannerRatingRepository;
    private final LeagueTeamRepository leagueTeamRepository;

    private static final Map<String, Integer> FORMAT_MAX_PLAYERS = new HashMap<>();
    static {
        FORMAT_MAX_PLAYERS.put("4vs4", 8);
        FORMAT_MAX_PLAYERS.put("5vs5", 10);
        FORMAT_MAX_PLAYERS.put("6vs6", 12);
        FORMAT_MAX_PLAYERS.put("7vs7", 14);
        FORMAT_MAX_PLAYERS.put("FOUR_VS_FOUR", 8);
        FORMAT_MAX_PLAYERS.put("FIVE_VS_FIVE", 10);
        FORMAT_MAX_PLAYERS.put("SIX_VS_SIX", 12);
        FORMAT_MAX_PLAYERS.put("SEVEN_VS_SEVEN", 14);
    }

    /**
     * 매치 방식에 따른 최대 인원 (양 팀 합산)
     */
    public static int getMaxPlayersByFormat(String format) {
        return FORMAT_MAX_PLAYERS.getOrDefault(format, 10);
    }

    /**
     * 매치 생성
     */
    @Transactional
    public MatchDto.DetailResponse createMatch(MatchDto.CreateRequest request, String userUid) {
        Team hostTeam = teamRepository.findByUid(request.getHostTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        // 팀 운영자 권한 확인
        if (!hostTeam.getOwnerUid().equals(userUid)) {
            throw new IllegalArgumentException("매치 생성 권한이 없습니다.");
        }

        FutsalMatch match = FutsalMatch.builder()
                .hostTeamUid(request.getHostTeamUid())
                .matchType(request.getMatchType())
                .matchFormat(request.getMatchFormat())
                .matchDate(request.getMatchDate())
                .matchTime(request.getMatchTime())
                .durationHours(request.getDurationHours())
                .stadiumName(request.getStadiumName())
                .stadiumAddress(request.getStadiumAddress())
                .fee(request.getFee() != null ? request.getFee() : 0)
                .regionSido(request.getRegionSido())
                .regionSigungu(request.getRegionSigungu())
                .additionalInfo(request.getAdditionalInfo())
                .matchRules(request.getMatchRules())
                .status(FutsalMatch.FutsalMatchStatus.RECRUITING)
                .build();

        match = matchRepository.save(match);
        return toDetailResponse(match);
    }

    /**
     * 매치 상세 조회
     */
    @Transactional(readOnly = true)
    public MatchDto.DetailResponse getMatchDetail(String uid) {
        return getMatchDetail(uid, null);
    }

    /**
     * 매치 상세 조회 (로그인 사용자 신청 여부 포함)
     */
    @Transactional(readOnly = true)
    public MatchDto.DetailResponse getMatchDetail(String uid, String userUid) {
        FutsalMatch match = matchRepository.findByUid(uid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));
        MatchDto.DetailResponse response = toDetailResponse(match, userUid);
        if (userUid != null && !userUid.isEmpty()) {
            boolean appliedAsTeam = matchApplicationRepository.existsByMatchUidAndApplicantUserUidAndStatus(
                    match.getUid(), userUid, MatchApplication.ApplicationStatus.APPROVED);
            // 게스트로 참여했는지도 확인
            boolean appliedAsGuest = false;
            if (!appliedAsTeam) {
                appliedAsGuest = guestRecruitmentRepository.findFirstByMatchUidOrderByCreatedDateDesc(match.getUid())
                        .map(recruitment -> guestApplicationRepository.findByRecruitmentUidAndUserUid(
                                recruitment.getUid(), userUid)
                                .filter(app -> app.getStatus() == GuestApplication.ApplicationStatus.APPROVED)
                                .isPresent())
                        .orElse(false);
            }
            response.setAlreadyApplied(appliedAsTeam || appliedAsGuest);
            response.setHasRatedManner(
                    mannerRatingRepository.existsByMatchUidAndRaterUserUid(match.getUid(), userUid));
        } else {
            response.setAlreadyApplied(false);
            response.setHasRatedManner(false);
        }
        return response;
    }

    /**
     * 매치 목록 조회
     */
    @Transactional(readOnly = true)
    public Page<MatchDto.ListResponse> getMatchList(String region, LocalDate date, 
            FutsalMatch.FutsalMatchStatus status, Pageable pageable) {
        Page<FutsalMatch> matches;
        
        if (date != null) {
            matches = matchRepository.findByMatchDate(date, pageable);
        } else if (status != null && region != null && !region.isEmpty()) {
            String[] parts = region.split(" ", 2);
            if (parts.length == 2) {
                matches = matchRepository.findByStatusAndRegionSidoAndSigungu(status, parts[0], parts[1], pageable);
            } else {
                matches = matchRepository.findByStatusAndRegion(status, region, pageable);
            }
        } else if (status != null) {
            matches = matchRepository.findByStatus(status, pageable);
        } else {
            matches = matchRepository.findAll(pageable);
        }
        
        return matches.map(this::toListResponse);
    }

    /**
     * 매치 목록 조회 - 시/군/구 이름으로만 조회 (도 필터 없이, regionCode 사용 시)
     */
    @Transactional(readOnly = true)
    public Page<MatchDto.ListResponse> getMatchListBySigungu(String sigungu, LocalDate date,
            FutsalMatch.FutsalMatchStatus status, Pageable pageable) {
        Page<FutsalMatch> matches;
        if (date != null) {
            matches = matchRepository.findByMatchDate(date, pageable);
        } else if (status != null && sigungu != null && !sigungu.isEmpty()) {
            matches = matchRepository.findByStatusAndSigungu(status, sigungu, pageable);
        } else if (status != null) {
            matches = matchRepository.findByStatus(status, pageable);
        } else {
            matches = matchRepository.findAll(pageable);
        }
        return matches.map(this::toListResponse);
    }

    /**
     * 날짜 범위별 매치 조회 (캘린더용) - 지역 필터 지원
     */
    @Transactional(readOnly = true)
    public Page<MatchDto.ListResponse> getMatchesByDateRange(LocalDate startDate, LocalDate endDate,
            String region, Pageable pageable) {
        Page<FutsalMatch> matches;
        if (region != null && !region.isEmpty()) {
            // 지역 필터가 있으면 "시도 시군구" 형태에서 파싱하여 regionSido/regionSigungu로 검색
            String[] parts = region.split(" ", 2);
            if (parts.length == 2) {
                matches = matchRepository.findByMatchDateBetweenAndRegionSidoAndRegionSigungu(
                        startDate, endDate, parts[0], parts[1], pageable);
            } else {
                matches = matchRepository.findByMatchDateBetween(startDate, endDate, pageable);
            }
        } else {
            matches = matchRepository.findByMatchDateBetween(startDate, endDate, pageable);
        }
        return matches.map(this::toListResponse);
    }

    /**
     * 날짜 범위별 매치 조회 - 시/군/구 이름으로만 조회 (도 필터 없이, regionCode 사용 시)
     */
    @Transactional(readOnly = true)
    public Page<MatchDto.ListResponse> getMatchesByDateRangeBySigungu(LocalDate startDate, LocalDate endDate,
            String sigungu, Pageable pageable) {
        Page<FutsalMatch> matches;
        if (sigungu != null && !sigungu.isEmpty()) {
            matches = matchRepository.findByMatchDateBetweenAndRegionSigungu(
                    startDate, endDate, sigungu, pageable);
        } else {
            matches = matchRepository.findByMatchDateBetween(startDate, endDate, pageable);
        }
        return matches.map(this::toListResponse);
    }

    /**
     * BR-06: 팀별 매치 조회 (주최팀 또는 상대팀으로 참여한 모든 매치)
     */
    @Transactional(readOnly = true)
    public Page<MatchDto.ListResponse> getMatchesByTeam(String teamUid, Pageable pageable) {
        return matchRepository.findByTeamUid(teamUid, pageable)
                .map(this::toListResponse);
    }

    /**
     * BR-06 + BR-08: 팀별 + 매치 타입별 조회
     */
    @Transactional(readOnly = true)
    public Page<MatchDto.ListResponse> getMatchesByTeamAndType(String teamUid, FutsalMatch.MatchType matchType, Pageable pageable) {
        return matchRepository.findByTeamUidAndMatchType(teamUid, matchType, pageable)
                .map(this::toListResponse);
    }

    /**
     * 팀별 날짜 범위 매치 조회 (캘린더용)
     */
    @Transactional(readOnly = true)
    public Page<MatchDto.ListResponse> getMatchesByTeamAndDateRange(String teamUid, LocalDate startDate, LocalDate endDate, Pageable pageable) {
        return matchRepository.findByTeamUidAndMatchDateBetween(teamUid, startDate, endDate, pageable)
                .map(this::toListResponse);
    }

    /**
     * 매치 신청
     */
    @Transactional
    public MatchDto.DetailResponse applyMatch(MatchDto.ApplyRequest request, String userUid) {
        // 매치 행 잠금을 트랜잭션 첫 조회로 잡는다(2026-12-01) — 동시 신청이 정원·중복 신청 확인을 함께 통과하거나,
        // 매치 취소(cancelMatch, 같은 잠금)와 엇갈려 취소된 매치에 참가비만 빠져나가는 일을 막는다. 잠금 순서: 매치 → 지갑.
        FutsalMatch match = matchRepository.findByUidForUpdate(request.getMatchUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));

        if (match.getStatus() != FutsalMatch.FutsalMatchStatus.RECRUITING) {
            throw new IllegalArgumentException("모집 중인 매치가 아닙니다.");
        }

        // 지난 경기에는 신청할 수 없다(2026-12-03) — 모집 상태가 남아 있어도 참가비만 빠져나가고 정산 대상이 된다
        java.time.LocalDateTime startAt = match.getMatchTime() != null
                ? java.time.LocalDateTime.of(match.getMatchDate(), match.getMatchTime())
                : match.getMatchDate().atTime(23, 59, 59);
        if (!java.time.LocalDateTime.now().isBefore(startAt)) {
            throw new IllegalArgumentException("이미 시작된 경기는 신청할 수 없습니다.");
        }

        Team applicantTeam = teamRepository.findByUid(request.getApplicantTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        // 신청 팀은 본인이 운영자이거나 소속(APPROVED/LEAVE_PENDING)된 팀이어야 한다(2026-12-03).
        // 확인이 없을 땐 아무 팀 UID로 신청해 친선경기 상대팀(guestTeamUid)을 남의 팀으로 바꿀 수 있었다.
        boolean belongs = userUid.equals(applicantTeam.getOwnerUid())
                || teamMemberRepository.findByTeamUidAndUserUid(applicantTeam.getUid(), userUid)
                        .map(m -> m.getStatus() == TeamMember.MemberStatus.APPROVED
                                || m.getStatus() == TeamMember.MemberStatus.LEAVE_PENDING)
                        .orElse(false);
        if (!belongs) {
            throw new IllegalArgumentException("소속된 팀으로만 신청할 수 있습니다.");
        }

        // 같은 사용자의 중복 신청 차단 — 팀 기준 확인만으로는 같은 사람이 두 번 신청할 수 있었다
        if (matchApplicationRepository.existsByMatchUidAndApplicantUserUidAndStatus(
                match.getUid(), userUid, MatchApplication.ApplicationStatus.APPROVED)) {
            throw new IllegalArgumentException("이미 신청한 매치입니다.");
        }

        // 팀 운영자 권한 확인
        if (!applicantTeam.getOwnerUid().equals(userUid)) {
            // throw new IllegalArgumentException("매치 신청 권한이 없습니다.");
        }

        // 친선·자체경기 모두 팀 안에서 하는 경기 — 주최 팀 소속만 신청할 수 있다(2026-12-12).
        // 예전엔 홈 화면에 모든 팀 매치가 떠서 다른 팀 사람이 신청할 수 있었다. 외부 인원은 게스트 모집으로 받는다.
        if (!match.getHostTeamUid().equals(applicantTeam.getUid())) {
            throw new IllegalArgumentException("우리 팀 매치에만 신청할 수 있습니다.");
        }

        // 친선경기(팀 당 참가비)는 팀당 한 건 — 자유 경기(개인 당)는 같은 팀 여러 명이 신청하므로 위의 사용자 기준 확인만 한다(2026-12-03).
        // 예전엔 자유 경기에도 팀 기준 확인을 해서 한 팀에서 한 명만 참가할 수 있었다. (CANCELLED/REJECTED는 재신청 허용)
        if (match.getMatchType() == FutsalMatch.MatchType.FRIENDLY
                && matchApplicationRepository.existsByMatchUidAndApplicantTeamUidAndStatus(
                request.getMatchUid(), request.getApplicantTeamUid(),
                MatchApplication.ApplicationStatus.APPROVED)) {
            throw new IllegalArgumentException("이미 신청한 매치입니다.");
        }

        // 정원 초과 확인
        int maxPlayers = getMaxPlayersByFormat(match.getMatchFormat());
        long currentApproved = matchApplicationRepository.countByMatchUidAndStatus(
                match.getUid(), MatchApplication.ApplicationStatus.APPROVED);
        if (currentApproved >= maxPlayers) {
            throw new IllegalArgumentException("모집 인원이 마감되었습니다.");
        }

        // 신청 저장
        MatchApplication application = MatchApplication.builder()
                .matchUid(match.getUid())
                .applicantTeamUid(request.getApplicantTeamUid())
                .applicantUserUid(userUid)
                .status(MatchApplication.ApplicationStatus.APPROVED)
                .message(request.getMessage())
                .build();
        matchApplicationRepository.save(application);

        // 참가비가 있으면 캐시 차감
        int fee = match.getFee() != null ? match.getFee() : 0;
        if (fee > 0) {
            CashDto.UseRequest useRequest = CashDto.UseRequest.builder()
                    .amount(fee)
                    .description("매치 참가비 (" + applicantTeam.getName() + " / " + match.getStadiumName() + ")")
                    .referenceUid(match.getUid())
                    .referenceType("MATCH")
                    .build();
            cashService.use(useRequest, userUid);
        }

        // 친선경기(FRIENDLY)는 인원이 다 차면 매칭 성사
        if (match.getMatchType() == FutsalMatch.MatchType.FRIENDLY) {
            // 주최팀 팀원의 신청이 상대팀을 주최팀으로 덮어쓰던 것 수정(2026-12-03) — 상대팀은 첫 외부 팀으로만 정한다
            if (match.getGuestTeamUid() == null && !match.getHostTeamUid().equals(applicantTeam.getUid())) {
                match.setGuestTeamUid(applicantTeam.getUid());
            }
            currentApproved = matchApplicationRepository.countByMatchUidAndStatus(
                    match.getUid(), MatchApplication.ApplicationStatus.APPROVED);
            if (currentApproved >= maxPlayers) {
                match.setStatus(FutsalMatch.FutsalMatchStatus.MATCHED);
            }
            match = matchRepository.save(match);
        }

        return toDetailResponse(match);
    }

    /**
     * 매치 삭제 (취소) — 참가비 전액 환불 + 알림
     */
    @Transactional
    public void cancelMatch(String matchUid, String userUid) {
        FutsalMatch match = matchRepository.findByUidForUpdate(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));

        Team hostTeam = teamRepository.findByUid(match.getHostTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        if (!hostTeam.getOwnerUid().equals(userUid)) {
            throw new IllegalArgumentException("매치 취소 권한이 없습니다.");
        }
        if (match.getStatus() == FutsalMatch.FutsalMatchStatus.CANCELLED) {
            throw new IllegalArgumentException("이미 취소된 매치입니다.");
        }
        // 팀에 이미 정산된 매치를 취소하면 참가자는 환불받고 팀은 정산금을 그대로 가져 회사가 떠안는다 —
        // 정산 집계는 취소된 매치의 환불을 상계하지 않는다(SettlementRepository.MATCH_ELIGIBLE). 정산 전이면 결제·환불 모두
        // 정산에서 빠지므로 경기 전에 미리 종료한 매치도 여기까지는 운영자가 취소할 수 있다.
        if (matchRepository.countSettledItems(matchUid) > 0) {
            throw new IllegalArgumentException("이미 정산된 매치는 취소할 수 없습니다. 고객센터로 문의해주세요.");
        }

        String stadiumName = match.getStadiumName() != null ? match.getStadiumName() : "";
        String matchInfo = match.getMatchDate() + " " + stadiumName;

        // 팀 신청자 환불 + 알림
        List<MatchApplication> approvedApps = matchApplicationRepository.findByMatchUidAndStatus(
                matchUid, MatchApplication.ApplicationStatus.APPROVED);
        Map<String, Integer> refundMap = netPaidByUser(matchUid);
        for (MatchApplication app : approvedApps) {
            int refundAmount = refundMap.getOrDefault(app.getApplicantUserUid(), 0);
            if (refundAmount > 0) {
                cashService.refund(app.getApplicantUserUid(), refundAmount,
                        "매치 취소 환불 (" + stadiumName + ")", matchUid, "MATCH");
            }
            notificationService.createNotification(
                    app.getApplicantUserUid(),
                    Notification.NotificationType.MATCH,
                    "매치가 취소되었습니다",
                    matchInfo + " 매치가 취소되어 참가비가 환불 처리되었습니다.",
                    matchUid, "MATCH", "/match-detail/" + matchUid);
            app.setStatus(MatchApplication.ApplicationStatus.CANCELLED);
            matchApplicationRepository.save(app);
        }

        // 연동된 게스트 모집 동시 취소 (승인된 게스트 참가비 환불 + 알림 포함)
        guestRecruitmentRepository.findFirstByMatchUidOrderByCreatedDateDesc(matchUid)
                .ifPresent(guestService::cancelRecruitmentForMatch);

        match.setStatus(FutsalMatch.FutsalMatchStatus.CANCELLED);
        matchRepository.save(match);
    }

    /**
     * 매치 수정 — OWNER 전용, RECRUITING 상태에서만 가능
     */
    @Transactional
    public MatchDto.DetailResponse updateMatch(String matchUid, MatchDto.UpdateRequest request, String userUid) {
        FutsalMatch match = matchRepository.findByUidForUpdate(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));
        Team hostTeam = teamRepository.findByUid(match.getHostTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (!hostTeam.getOwnerUid().equals(userUid)) {
            throw new IllegalArgumentException("매치 수정 권한이 없습니다.");
        }
        if (match.getStatus() != FutsalMatch.FutsalMatchStatus.RECRUITING) {
            throw new IllegalArgumentException("모집 중인 매치만 수정할 수 있습니다.");
        }
        if (request.getMatchDate() != null) match.setMatchDate(request.getMatchDate());
        if (request.getMatchTime() != null) match.setMatchTime(request.getMatchTime());
        if (request.getDurationHours() != null) match.setDurationHours(request.getDurationHours());
        if (request.getStadiumName() != null) match.setStadiumName(request.getStadiumName());
        if (request.getStadiumAddress() != null) match.setStadiumAddress(request.getStadiumAddress());
        if (request.getMatchFormat() != null) {
            long approved = matchApplicationRepository.countByMatchUidAndStatus(
                    matchUid, MatchApplication.ApplicationStatus.APPROVED);
            if (approved > getMaxPlayersByFormat(request.getMatchFormat())) {
                throw new IllegalArgumentException("이미 신청한 인원보다 적은 방식으로 바꿀 수 없습니다.");
            }
            match.setMatchFormat(request.getMatchFormat());
        }
        if (request.getFee() != null && !request.getFee().equals(match.getFee())) {
            // 신청자가 있으면 참가비 변경 불가(2026-12-04) — 먼저 낸 사람과 나중에 낸 사람의 금액이 달라진다
            if (matchApplicationRepository.countByMatchUidAndStatus(matchUid, MatchApplication.ApplicationStatus.APPROVED) > 0) {
                throw new IllegalArgumentException("신청자가 있는 매치는 참가비를 바꿀 수 없습니다.");
            }
            if (request.getFee() < 0) throw new IllegalArgumentException("참가비가 올바르지 않습니다.");
            match.setFee(request.getFee());
        }
        if (request.getAdditionalInfo() != null) match.setAdditionalInfo(request.getAdditionalInfo());
        if (request.getMatchRules() != null) match.setMatchRules(request.getMatchRules());
        // 지난 일시로 바꿀 수 없다(2026-12-04)
        if (request.getMatchDate() != null || request.getMatchTime() != null) {
            java.time.LocalDateTime startAt = match.getMatchTime() != null
                    ? java.time.LocalDateTime.of(match.getMatchDate(), match.getMatchTime())
                    : match.getMatchDate().atTime(23, 59, 59);
            if (!java.time.LocalDateTime.now().isBefore(startAt)) {
                throw new IllegalArgumentException("경기 일시는 현재 이후로만 바꿀 수 있습니다.");
            }
        }
        match = matchRepository.save(match);
        return toDetailResponse(match);
    }

    /**
     * 개인 매치 신청 취소 — N일 전까지만 가능, 참가비 환불
     */
    @Transactional
    public void cancelMyApplication(String matchUid, String userUid) {
        // 매치 행 잠금(2026-12-01) — 취소 연타 시 두 요청이 같은 netPaidByUser를 보고 두 번 환불하던 것을 막는다.
        FutsalMatch match = matchRepository.findByUidForUpdate(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));

        MatchApplication application = matchApplicationRepository
                .findByMatchUidAndStatus(matchUid, MatchApplication.ApplicationStatus.APPROVED)
                .stream()
                .filter(a -> a.getApplicantUserUid().equals(userUid))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("신청 내역을 찾을 수 없습니다."));

        MatchConfig config = matchConfigRepository.findByUid("default")
                .orElse(MatchConfig.builder().uid("default").cancelDaysBeforeMatch(1).build());

        LocalDate cancelDeadline = LocalDate.now().plusDays(config.getCancelDaysBeforeMatch());
        if (!match.getMatchDate().isAfter(cancelDeadline)) {
            throw new IllegalArgumentException(
                    "취소 기한이 지났습니다. 경기 " + config.getCancelDaysBeforeMatch() + "일 전까지만 취소 가능합니다.");
        }

        int refundAmount = netPaidByUser(matchUid).getOrDefault(userUid, 0);
        if (refundAmount > 0) {
            cashService.refund(userUid, refundAmount,
                    "매치 신청 취소 환불 (" + match.getStadiumName() + ")", matchUid, "MATCH");
        }

        application.setStatus(MatchApplication.ApplicationStatus.CANCELLED);
        matchApplicationRepository.save(application);

        // 자리가 났으니 다시 모집 상태로(2026-12-03) — 예전엔 MATCHED로 남아 빈자리에 아무도 신청할 수 없었다.
        // 친선경기 상대팀의 신청이 모두 빠지면 상대팀 지정도 풀어준다.
        if (match.getGuestTeamUid() != null
                && matchApplicationRepository.findByMatchUidAndStatus(matchUid, MatchApplication.ApplicationStatus.APPROVED)
                        .stream().noneMatch(a -> match.getGuestTeamUid().equals(a.getApplicantTeamUid()))) {
            match.setGuestTeamUid(null);
        }
        if (match.getStatus() == FutsalMatch.FutsalMatchStatus.MATCHED) {
            match.setStatus(FutsalMatch.FutsalMatchStatus.RECRUITING);
        }
        matchRepository.save(match);
    }

    /**
     * 사용자별로 이 매치에 내고 아직 돌려받지 않은 참가비 (USE 합계 − REFUND 합계).
     * 신청 취소 → 재신청 → 취소를 하면 USE가 두 건 남는데, USE만 더하면 이미 환불한 1회분까지 또 환불됐다(2026-10 수정).
     */
    private Map<String, Integer> netPaidByUser(String matchUid) {
        Map<String, Integer> net = new HashMap<>();
        for (CashTransaction tx : cashTransactionRepository
                .findByReferenceUidAndReferenceTypeAndType(matchUid, "MATCH", CashTransaction.TransactionType.USE)) {
            net.merge(tx.getUserUid(), tx.getAmount(), Integer::sum);
        }
        for (CashTransaction tx : cashTransactionRepository
                .findByReferenceUidAndReferenceTypeAndType(matchUid, "MATCH", CashTransaction.TransactionType.REFUND)) {
            net.merge(tx.getUserUid(), -tx.getAmount(), Integer::sum);
        }
        return net;
    }

    /**
     * 매치 설정 조회
     */
    @Transactional(readOnly = true)
    public MatchDto.ConfigResponse getMatchConfig() {
        MatchConfig config = matchConfigRepository.findByUid("default")
                .orElse(MatchConfig.builder().uid("default").cancelDaysBeforeMatch(1).build());
        return MatchDto.ConfigResponse.builder()
                .cancelDaysBeforeMatch(config.getCancelDaysBeforeMatch())
                .build();
    }

    /**
     * 매치 설정 수정 — 관리자 전용
     */
    @Transactional
    public MatchDto.ConfigResponse updateMatchConfig(MatchDto.ConfigUpdateRequest request) {
        MatchConfig config = matchConfigRepository.findByUid("default")
                .orElse(MatchConfig.builder().uid("default").cancelDaysBeforeMatch(1).build());
        config.setCancelDaysBeforeMatch(request.getCancelDaysBeforeMatch());
        config = matchConfigRepository.save(config);
        return MatchDto.ConfigResponse.builder()
                .cancelDaysBeforeMatch(config.getCancelDaysBeforeMatch())
                .build();
    }

    /**
     * 경기 종료 및 결과 입력
     */
    @Transactional
    public MatchDto.DetailResponse completeMatch(MatchDto.CompleteMatchRequest request, String userUid) {
        // 취소(cancelMatch)와 같은 행 잠금 — 동시에 실행돼도 '취소 후 종료'로 상태가 꼬이지 않게(2026-12-15)
        FutsalMatch match = matchRepository.findByUidForUpdate(request.getMatchUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));

        Team hostTeam = teamRepository.findByUid(match.getHostTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        // 팀 운영자 또는 MANAGER — 상세 화면(isTeamOwner)이 MANAGER에게도 종료 버튼을 보여주는데 서버가 운영자만 받아 실패했다(2026-12-03)
        // + 스코어 입력을 위임받은 참석자(2026-12-15). 위임받은 사람은 경기 시작 후에만 종료할 수 있다(종료되면 정산 대상)
        boolean isManager = isHostManager(hostTeam, userUid);
        boolean isDelegate = !isManager && isActiveScoreDelegate(match, userUid);
        if (!isManager && !isDelegate) {
            throw new IllegalArgumentException("경기 종료 권한이 없습니다.");
        }

        // 취소(참가비 환불 완료)된 매치를 완료로 되돌리면 상태가 꼬인다
        if (match.getStatus() == FutsalMatch.FutsalMatchStatus.CANCELLED) {
            throw new IllegalArgumentException("취소된 매치는 종료할 수 없습니다.");
        }
        if (isDelegate) {
            LocalDateTime start = LocalDateTime.of(match.getMatchDate(),
                    match.getMatchTime() != null ? match.getMatchTime() : java.time.LocalTime.MIN);
            if (LocalDateTime.now().isBefore(start)) {
                throw new IllegalArgumentException("경기가 시작된 뒤에 종료할 수 있습니다.");
            }
        }
        if (request.getHomeScore() != null && (request.getHomeScore() < 0 || request.getHomeScore() > 99)
                || request.getAwayScore() != null && (request.getAwayScore() < 0 || request.getAwayScore() > 99)) {
            throw new IllegalArgumentException("득점은 0~99 사이로 입력해주세요.");
        }

        // 상태 변경
        match.setStatus(FutsalMatch.FutsalMatchStatus.COMPLETED);
        if (request.getHomeScore() != null) {
            match.setHomeScore(request.getHomeScore());
        }
        if (request.getAwayScore() != null) {
            match.setAwayScore(request.getAwayScore());
        }
        match = matchRepository.save(match);

        return toDetailResponse(match, userUid);
    }

    /** 주최 팀 운영자 또는 APPROVED MANAGER/OWNER */
    private boolean isHostManager(Team hostTeam, String userUid) {
        if (hostTeam == null || userUid == null) return false;
        if (userUid.equals(hostTeam.getOwnerUid())) return true;
        return teamMemberRepository.findByTeamUidAndUserUid(hostTeam.getUid(), userUid)
                .map(m -> m.getStatus() == TeamMember.MemberStatus.APPROVED
                        && (m.getRole() == TeamMember.MemberRole.MANAGER || m.getRole() == TeamMember.MemberRole.OWNER))
                .orElse(false);
    }

    /** 이 매치에 팀 신청자(APPROVED)로 참석하는가 — 게스트(GuestApplication)는 해당 없음 */
    private boolean isApprovedAttendee(String matchUid, String userUid) {
        if (userUid == null) return false;
        return matchApplicationRepository.findByMatchUidAndStatus(matchUid, MatchApplication.ApplicationStatus.APPROVED)
                .stream().anyMatch(a -> userUid.equals(a.getApplicantUserUid()));
    }

    /** 위임받은 사람이 지금도 참석자일 때만 위임이 유효하다(신청 취소하면 권한도 없어짐) */
    private boolean isActiveScoreDelegate(FutsalMatch match, String userUid) {
        return userUid != null && userUid.equals(match.getScoreDelegateUid())
                && isApprovedAttendee(match.getUid(), userUid);
    }

    /**
     * 스코어 입력 권한 위임(2026-12-15) — 주최 팀 운영진이 경기마다 참석자 1명에게 맡긴다. 게스트 제외.
     * delegateUserUid가 비어 있으면 위임 해제. 새로 위임받은 사람에게 알림.
     */
    @Transactional
    public MatchDto.DetailResponse assignScoreDelegate(String matchUid, String delegateUserUid, String userUid) {
        FutsalMatch match = matchRepository.findByUidForUpdate(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));
        Team hostTeam = teamRepository.findByUid(match.getHostTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (!isHostManager(hostTeam, userUid)) {
            throw new IllegalArgumentException("스코어 입력 권한을 위임할 권한이 없습니다.");
        }
        if (match.getStatus() == FutsalMatch.FutsalMatchStatus.CANCELLED) {
            throw new IllegalArgumentException("취소된 매치입니다.");
        }

        String target = (delegateUserUid == null || delegateUserUid.isBlank()) ? null : delegateUserUid.trim();
        if (target != null && !isApprovedAttendee(matchUid, target)) {
            throw new IllegalArgumentException("이 경기 참석자에게만 위임할 수 있습니다. (게스트 제외)");
        }
        String previous = match.getScoreDelegateUid();
        match.setScoreDelegateUid(target);
        match = matchRepository.save(match);

        if (target != null && !target.equals(previous)) {
            String matchInfo = match.getMatchDate() + " " + (match.getStadiumName() != null ? match.getStadiumName() : "");
            notificationService.createNotification(
                    target,
                    Notification.NotificationType.MATCH,
                    "스코어 입력 권한을 받았습니다",
                    hostTeam.getName() + " " + matchInfo.trim() + " 경기의 스코어 입력을 맡게 되었습니다. 경기가 끝나면 스코어를 입력해주세요.",
                    matchUid, "MATCH", "/match-detail/" + matchUid);
        }
        return toDetailResponse(match, userUid);
    }

    /**
     * 스코어 입력·수정(2026-12-15) — 운영진 또는 위임받은 참석자. 경기 시작 후에만, 경기 상태(종료 여부)는 바꾸지 않는다.
     * 종료(정산 대상이 됨)는 여전히 운영진만 '경기종료'로 한다.
     */
    @Transactional
    public MatchDto.DetailResponse updateScore(String matchUid, MatchDto.ScoreRequest request, String userUid) {
        FutsalMatch match = matchRepository.findByUidForUpdate(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));
        Team hostTeam = teamRepository.findByUid(match.getHostTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (!isHostManager(hostTeam, userUid) && !isActiveScoreDelegate(match, userUid)) {
            throw new IllegalArgumentException("스코어 입력 권한이 없습니다.");
        }
        if (match.getStatus() == FutsalMatch.FutsalMatchStatus.CANCELLED) {
            throw new IllegalArgumentException("취소된 매치입니다.");
        }
        LocalDateTime start = LocalDateTime.of(match.getMatchDate(),
                match.getMatchTime() != null ? match.getMatchTime() : java.time.LocalTime.MIN);
        if (LocalDateTime.now().isBefore(start)) {
            throw new IllegalArgumentException("경기가 시작된 뒤에 스코어를 입력할 수 있습니다.");
        }
        match.setHomeScore(request.getHomeScore());
        match.setAwayScore(request.getAwayScore());
        match = matchRepository.save(match);
        return toDetailResponse(match, userUid);
    }

    /**
     * 내 매치 신청 내역 조회
     */
    @Transactional(readOnly = true)
    public List<MatchDto.MyApplicationResponse> getMyApplications(String userUid) {
        return matchApplicationRepository.findByApplicantUserUidOrderByCreatedDateDesc(userUid)
                .stream()
                .map(app -> {
                    FutsalMatch match = matchRepository.findByUid(app.getMatchUid()).orElse(null);
                    Team hostTeam = match != null ? teamRepository.findByUid(match.getHostTeamUid()).orElse(null) : null;
                    return MatchDto.MyApplicationResponse.builder()
                            .applicationUid(app.getUid())
                            .matchUid(app.getMatchUid())
                            .hostTeamName(hostTeam != null ? hostTeam.getName() : "")
                            .stadiumName(match != null ? match.getStadiumName() : "")
                            .matchDate(match != null ? match.getMatchDate() : null)
                            .matchTime(match != null ? (match.getMatchTime() != null ? match.getMatchTime().toString() : null) : null)
                            .matchType(match != null && match.getMatchType() != null ? match.getMatchType().name() : "")
                            .matchFormat(match != null && match.getMatchFormat() != null ? match.getMatchFormat() : "")
                            .matchStatus(match != null && match.getStatus() != null ? match.getStatus().name() : "")
                            .applicationStatus(app.getStatus() != null ? app.getStatus().name() : "")
                            .appliedAt(app.getCreatedDate())
                            .build();
                })
                .collect(Collectors.toList());
    }

    private MatchDto.DetailResponse toDetailResponse(FutsalMatch match) {
        return toDetailResponse(match, null);
    }

    private MatchDto.DetailResponse toDetailResponse(FutsalMatch match, String currentUserUid) {
        Team hostTeam = teamRepository.findByUid(match.getHostTeamUid()).orElse(null);
        Team guestTeam = match.getGuestTeamUid() != null ? 
                teamRepository.findByUid(match.getGuestTeamUid()).orElse(null) : null;

        int maxPlayers = getMaxPlayersByFormat(match.getMatchFormat());
        long currentPlayers = matchApplicationRepository.countByMatchUidAndStatus(
                match.getUid(), MatchApplication.ApplicationStatus.APPROVED);

        // 참여자 명단 조회 - 매치 신청자 (팀 vs 팀)
        List<MatchApplication> applications = matchApplicationRepository.findByMatchUidAndStatus(
                match.getUid(), MatchApplication.ApplicationStatus.APPROVED);
        List<MatchDto.ParticipantInfo> participants = new java.util.ArrayList<>(applications.stream()
                .map(app -> {
                    User user = userRepository.findById(app.getApplicantUserUid()).orElse(null);
                    Team applicantTeam = teamRepository.findByUid(app.getApplicantTeamUid()).orElse(null);
                    return MatchDto.ParticipantInfo.builder()
                            .uid(app.getApplicantUserUid())
                            .name(user != null ? user.getActualName() : "알 수 없음")
                            .teamName(applicantTeam != null ? applicantTeam.getName() : "")
                            .profileImageUrl(user != null ? user.getProfileImageUrl() : null)
                            .guest(false)
                            .build();
                })
                .collect(Collectors.toList()));

        // 게스트 모집 참여자도 포함
        guestRecruitmentRepository.findFirstByMatchUidOrderByCreatedDateDesc(match.getUid())
                .ifPresent(recruitment -> {
                    List<GuestApplication> guestApps = guestApplicationRepository.findByRecruitmentUidAndStatus(
                            recruitment.getUid(), GuestApplication.ApplicationStatus.APPROVED);
                    guestApps.forEach(gApp -> {
                        User gUser = userRepository.findById(gApp.getUserUid()).orElse(null);
                        participants.add(MatchDto.ParticipantInfo.builder()
                                .uid(gApp.getUserUid())
                                .name(gUser != null ? gUser.getActualName() : "알 수 없음")
                                .teamName("게스트")
                                .profileImageUrl(gUser != null ? gUser.getProfileImageUrl() : null)
                                .guest(true)
                                .build());
                    });
                });

        // 현재 사용자가 팀 운영자 또는 매니저인지 확인
        // MANAGER 역할도 경기 종료 등 관리 권한 부여 — 서버 권한 확인과 같게 APPROVED 소속만(2026-12-15)
        boolean isTeamOwner = isHostManager(hostTeam, currentUserUid);

        // 스코어 입력 위임 — 위임받은 사람이 신청을 취소했으면 없는 것으로 본다
        final String delegateUid = match.getScoreDelegateUid();
        boolean delegateActive = delegateUid != null
                && applications.stream().anyMatch(a -> delegateUid.equals(a.getApplicantUserUid()));
        String delegateName = delegateActive
                ? participants.stream().filter(p -> delegateUid.equals(p.getUid())).map(MatchDto.ParticipantInfo::getName).findFirst().orElse(null)
                : null;

        return MatchDto.DetailResponse.builder()
                .uid(match.getUid())
                .hostTeamUid(match.getHostTeamUid())
                .hostTeamName(hostTeam != null ? hostTeam.getName() : "")
                .hostTeamLogoUrl(hostTeam != null ? hostTeam.getLogoFileUid() : null)
                .hostTeamMannerScore(hostTeam != null ? hostTeam.getMannerScore() : 0.0)
                .guestTeamUid(match.getGuestTeamUid())
                .guestTeamName(guestTeam != null ? guestTeam.getName() : "")
                .guestTeamLogoUrl(guestTeam != null ? guestTeam.getLogoFileUid() : null)
                .matchType(match.getMatchType())
                .matchFormat(match.getMatchFormat())
                .matchDate(match.getMatchDate())
                .matchTime(match.getMatchTime())
                .durationHours(match.getDurationHours())
                .stadiumName(match.getStadiumName())
                .stadiumAddress(match.getStadiumAddress())
                .fee(match.getFee())
                .regionSido(match.getRegionSido())
                .regionSigungu(match.getRegionSigungu())
                .additionalInfo(match.getAdditionalInfo())
                .matchRules(match.getMatchRules())
                .homeScore(match.getHomeScore())
                .awayScore(match.getAwayScore())
                .status(match.getStatus())
                .maxPlayers(maxPlayers)
                .currentPlayers((int) currentPlayers)
                .participants(participants)
                .isTeamOwner(isTeamOwner)
                .guestTeamMannerScore(guestTeam != null ? guestTeam.getMannerScore() : 0.0)
                .createdDate(match.getCreatedDate())
                .genderType(hostTeam != null ? hostTeam.getGenderType() : null)
                .ageGroups(hostTeam != null ? hostTeam.getAgeGroups() : null)
                .leagueRanking(resolveLeagueRanking(match.getHostTeamUid()))
                .scoreDelegateUid(delegateActive ? match.getScoreDelegateUid() : null)
                .scoreDelegateName(delegateName)
                .canEditScore(isTeamOwner || (delegateActive && match.getScoreDelegateUid().equals(currentUserUid)))
                .build();
    }

    private MatchDto.ListResponse toListResponse(FutsalMatch match) {
        Team hostTeam = teamRepository.findByUid(match.getHostTeamUid()).orElse(null);
        String region = "";
        if (hostTeam != null) {
            region = (hostTeam.getRegionSido() != null ? hostTeam.getRegionSido() : "")
                    + " " + (hostTeam.getRegionSigungu() != null ? hostTeam.getRegionSigungu() : "");
        }

        int maxPlayers = getMaxPlayersByFormat(match.getMatchFormat());
        long currentPlayers = matchApplicationRepository.countByMatchUidAndStatus(
                match.getUid(), MatchApplication.ApplicationStatus.APPROVED);

        boolean hasGuestRecruitment = guestRecruitmentRepository
                .existsByMatchUidAndStatusIn(match.getUid(),
                        java.util.Arrays.asList(
                                com.ttwijang.cms.entity.GuestRecruitment.RecruitmentStatus.RECRUITING,
                                com.ttwijang.cms.entity.GuestRecruitment.RecruitmentStatus.COMPLETED));

        Integer guestCurrentMembers = null;
        Integer guestMaxMembers = null;
        if (hasGuestRecruitment) {
            java.util.Optional<com.ttwijang.cms.entity.GuestRecruitment> guestOpt =
                    guestRecruitmentRepository.findFirstByMatchUidOrderByCreatedDateDesc(match.getUid());
            if (guestOpt.isPresent()) {
                com.ttwijang.cms.entity.GuestRecruitment guest = guestOpt.get();
                guestCurrentMembers = (int) guestApplicationRepository.countByRecruitmentUidAndStatus(
                        guest.getUid(), GuestApplication.ApplicationStatus.APPROVED);
                guestMaxMembers = guest.getMaxGuests();
            }
        }

        int teamMemberCount = (int) currentPlayers;

        return MatchDto.ListResponse.builder()
                .uid(match.getUid())
                .hostTeamUid(match.getHostTeamUid())
                .hostTeamName(hostTeam != null ? hostTeam.getName() : "")
                .hostTeamLogoUrl(hostTeam != null ? hostTeam.getLogoFileUid() : null)
                .hostTeamMannerScore(hostTeam != null ? hostTeam.getMannerScore() : 0.0)
                .matchType(match.getMatchType())
                .matchFormat(match.getMatchFormat())
                .matchDate(match.getMatchDate())
                .matchTime(match.getMatchTime())
                .durationHours(match.getDurationHours())
                .stadiumName(match.getStadiumName())
                .region(region.trim())
                .fee(match.getFee())
                .status(match.getStatus())
                .maxPlayers(maxPlayers)
                .currentPlayers((int) currentPlayers)
                .hasGuestRecruitment(hasGuestRecruitment)
                .guestCurrentMembers(guestCurrentMembers)
                .guestMaxMembers(guestMaxMembers)
                .teamMemberCount(teamMemberCount)
                .build();
    }

    private Integer resolveLeagueRanking(String teamUid) {
        Integer ranking = null;
        for (LeagueTeam lt : leagueTeamRepository.findByTeamUid(teamUid)) {
            if (lt.getRanking() != null && lt.getRanking() > 0
                    && (ranking == null || lt.getRanking() < ranking)) {
                ranking = lt.getRanking();
            }
        }
        return ranking;
    }
}
