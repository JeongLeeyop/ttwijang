package com.ttwijang.cms.api.guest.service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.persistence.EntityManager;
import javax.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.cash.dto.CashDto;
import com.ttwijang.cms.api.cash.repository.CashTransactionRepository;
import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.guest.dto.GuestDto;
import com.ttwijang.cms.api.guest.repository.GuestApplicationRepository;
import com.ttwijang.cms.api.guest.repository.GuestRecruitmentRepository;
import com.ttwijang.cms.api.match.repository.MatchApplicationRepository;
import com.ttwijang.cms.api.match.repository.MatchConfigRepository;
import com.ttwijang.cms.api.match.service.MatchService;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.FutsalMatch;
import com.ttwijang.cms.entity.GuestApplication;
import com.ttwijang.cms.entity.GuestRecruitment;
import com.ttwijang.cms.entity.MatchConfig;
import com.ttwijang.cms.entity.MatchApplication;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamMember;
import com.ttwijang.cms.entity.User;
import com.ttwijang.cms.api.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GuestService {

    private final GuestRecruitmentRepository recruitmentRepository;
    private final GuestApplicationRepository applicationRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final MatchApplicationRepository matchApplicationRepository;
    private final UserRepository userRepository;
    private final CashService cashService;
    private final CashTransactionRepository cashTransactionRepository;
    private final NotificationService notificationService;
    private final MatchConfigRepository matchConfigRepository;
    private final EntityManager entityManager;

    private static final int MAX_RECRUITMENT_DAYS = 7;

    /**
     * 게스트 모집 생성
     */
    @Transactional
    public GuestDto.DetailResponse createRecruitment(GuestDto.CreateRequest request, String userUid) {
        Team team = teamRepository.findByUid(request.getTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        // 팀 운영자 권한 확인
        if (!team.getOwnerUid().equals(userUid)) {
            throw new IllegalArgumentException("게스트 모집 권한이 없습니다.");
        }

        // 7일 이내 경기만 모집 가능
        LocalDate today = LocalDate.now();
        LocalDate maxDate = today.plusDays(MAX_RECRUITMENT_DAYS);
        if (request.getMatchDate().isBefore(today) || request.getMatchDate().isAfter(maxDate)) {
            throw new IllegalArgumentException("게스트 모집은 오늘부터 7일 이내의 경기만 가능합니다.");
        }

        // 중복 모집 방지: 같은 팀이 같은 매치(또는 같은 날짜)에 이미 모집 중인지 확인
        java.util.List<GuestRecruitment.RecruitmentStatus> activeStatuses =
                java.util.Arrays.asList(GuestRecruitment.RecruitmentStatus.RECRUITING, GuestRecruitment.RecruitmentStatus.COMPLETED);
        if (request.getMatchUid() != null && !request.getMatchUid().isEmpty()) {
            if (recruitmentRepository.existsByTeamUidAndMatchUidAndStatusIn(
                    request.getTeamUid(), request.getMatchUid(), activeStatuses)) {
                throw new IllegalArgumentException("해당 매치에 이미 게스트 모집이 등록되어 있습니다.");
            }
        } else {
            if (recruitmentRepository.existsByTeamUidAndMatchDateAndStatusIn(
                    request.getTeamUid(), request.getMatchDate(), activeStatuses)) {
                throw new IllegalArgumentException("해당 날짜에 이미 게스트 모집이 등록되어 있습니다.");
            }
        }

        GuestRecruitment recruitment = GuestRecruitment.builder()
                .teamUid(request.getTeamUid())
                .matchUid(request.getMatchUid())
                .matchDate(request.getMatchDate())
                .matchTime(request.getMatchTime())
                .stadiumName(request.getStadiumName())
                .stadiumAddress(request.getStadiumAddress())
                .regionSido(request.getRegionSido())
                .regionSigungu(request.getRegionSigungu())
                .genderType(request.getGenderType())
                .ageGroups(request.getAgeGroups())
                .positionType(request.getPositionType())
                .maxGuests(request.getMaxGuests())
                .currentGuests(0)
                .fee(request.getFee() != null ? request.getFee() : 0)
                .guaranteedMinutes(request.getGuaranteedMinutes())
                .additionalInfo(request.getAdditionalInfo())
                .status(GuestRecruitment.RecruitmentStatus.RECRUITING)
                .build();

        recruitment = recruitmentRepository.save(recruitment);
        return toDetailResponse(recruitment);
    }

    /**
     * 게스트 모집 상세 조회
     */
    @Transactional(readOnly = true)
    public GuestDto.DetailResponse getRecruitmentDetail(String uid) {
        return getRecruitmentDetail(uid, null);
    }

    /**
     * 게스트 모집 상세 조회 (로그인 사용자 신청 여부 포함)
     */
    @Transactional(readOnly = true)
    public GuestDto.DetailResponse getRecruitmentDetail(String uid, String userUid) {
        GuestRecruitment recruitment = recruitmentRepository.findByUid(uid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게스트 모집입니다."));
        GuestDto.DetailResponse response = toDetailResponse(recruitment);
        if (userUid != null && !userUid.isEmpty()) {
            // 취소·거절한 신청은 "신청함"이 아니다(2026-12-09) — 게스트 신청 취소 후 다시 신청할 수 있어야 한다.
            response.setAlreadyApplied(applicationRepository.findByRecruitmentUidAndUserUid(recruitment.getUid(), userUid)
                    .map(a -> isActive(a.getStatus()))
                    .orElse(false));
            response.setIsTeamOwner(isTeamManager(recruitment.getTeamUid(), userUid));
        } else {
            response.setAlreadyApplied(false);
            response.setIsTeamOwner(false);
        }
        return response;
    }

    /**
     * 게스트 모집 목록 조회
     */
    @Transactional(readOnly = true)
    public Page<GuestDto.ListResponse> getRecruitmentList(String region, LocalDate date,
            GuestRecruitment.RecruitmentStatus status, Pageable pageable) {
        Page<GuestRecruitment> recruitments;

        if (date != null) {
            recruitments = recruitmentRepository.findByMatchDate(date, pageable);
        } else if (status != null && region != null && !region.isEmpty()) {
            String[] parts = region.split(" ", 2);
            if (parts.length == 2) {
                recruitments = recruitmentRepository.findByStatusAndRegionSidoAndSigungu(status, parts[0], parts[1], pageable);
            } else {
                recruitments = recruitmentRepository.findByStatusAndRegion(status, region, pageable);
            }
        } else if (status != null) {
            recruitments = recruitmentRepository.findByStatus(status, pageable);
        } else {
            recruitments = recruitmentRepository.findAll(pageable);
        }

        return recruitments.map(this::toListResponse);
    }

    /**
     * 게스트 모집 목록 조회 - 시/군/구 이름으로만 조회 (도 필터 없이, regionCode 사용 시)
     */
    @Transactional(readOnly = true)
    public Page<GuestDto.ListResponse> getRecruitmentListBySigungu(String sigungu, LocalDate date,
            GuestRecruitment.RecruitmentStatus status, Pageable pageable) {
        Page<GuestRecruitment> recruitments;
        if (date != null) {
            recruitments = recruitmentRepository.findByMatchDate(date, pageable);
        } else if (status != null && sigungu != null && !sigungu.isEmpty()) {
            recruitments = recruitmentRepository.findByStatusAndSigungu(status, sigungu, pageable);
        } else if (status != null) {
            recruitments = recruitmentRepository.findByStatus(status, pageable);
        } else {
            recruitments = recruitmentRepository.findAll(pageable);
        }
        return recruitments.map(this::toListResponse);
    }

    /**
     * 날짜 범위별 게스트 모집 조회 (캘린더용) - 지역 필터 지원
     */
    @Transactional(readOnly = true)
    public Page<GuestDto.ListResponse> getRecruitmentsByDateRange(LocalDate startDate, LocalDate endDate,
            String region, Pageable pageable) {
        Page<GuestRecruitment> recruitments;
        if (region != null && !region.isEmpty()) {
            String[] parts = region.split(" ", 2);
            if (parts.length == 2) {
                recruitments = recruitmentRepository.findByMatchDateBetweenAndRegionSidoAndRegionSigungu(
                        startDate, endDate, parts[0], parts[1], pageable);
            } else {
                recruitments = recruitmentRepository.findByMatchDateBetween(startDate, endDate, pageable);
            }
        } else {
            recruitments = recruitmentRepository.findByMatchDateBetween(startDate, endDate, pageable);
        }
        return recruitments.map(this::toListResponse);
    }

    /**
     * 날짜 범위별 게스트 모집 조회 - 시/군/구 이름으로만 조회 (도 필터 없이, regionCode 사용 시)
     */
    @Transactional(readOnly = true)
    public Page<GuestDto.ListResponse> getRecruitmentsByDateRangeBySigungu(LocalDate startDate, LocalDate endDate,
            String sigungu, Pageable pageable) {
        Page<GuestRecruitment> recruitments;
        if (sigungu != null && !sigungu.isEmpty()) {
            recruitments = recruitmentRepository.findByMatchDateBetweenAndRegionSigungu(
                    startDate, endDate, sigungu, pageable);
        } else {
            recruitments = recruitmentRepository.findByMatchDateBetween(startDate, endDate, pageable);
        }
        return recruitments.map(this::toListResponse);
    }

    /**
     * 게스트 신청
     */
    @Transactional
    public GuestDto.ApplicationResponse applyAsGuest(GuestDto.ApplyRequest request, String userUid) {
        // 모집 행 잠금(2026-12-01) — 없으면 동시 신청이 정원·중복 신청 확인을 함께 통과하고(참가비 이중 차감, currentGuests 유실),
        // 모집 취소와 엇갈린 신청은 환불 대상에서 빠졌다. 잠금 순서: 모집 → 지갑.
        GuestRecruitment recruitment = recruitmentRepository.findByUidForUpdate(request.getRecruitmentUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게스트 모집입니다."));

        if (recruitment.getStatus() != GuestRecruitment.RecruitmentStatus.RECRUITING) {
            throw new IllegalArgumentException("모집 중인 게스트가 아닙니다.");
        }

        // 이미 신청했는지 확인 — 취소·거절한 신청은 그 행을 다시 쓴다((recruitmentUid, userUid) 유니크 제약, 2026-12-09)
        GuestApplication previous = applicationRepository
                .findByRecruitmentUidAndUserUid(request.getRecruitmentUid(), userUid).orElse(null);
        if (previous != null && isActive(previous.getStatus())) {
            throw new IllegalArgumentException("이미 신청하셨습니다.");
        }

        // 모집 마감 확인
        if (recruitment.getCurrentGuests() >= recruitment.getMaxGuests()) {
            throw new IllegalArgumentException("모집이 마감되었습니다.");
        }

        // 자기 소속 팀 또는 자기가 만든 팀의 게스트 모집에는 신청 불가
        String recruitTeamUid = recruitment.getTeamUid();
        if (recruitTeamUid != null) {
            // 팀 소유자(운영자) 확인
            Team recruitTeam = teamRepository.findByUid(recruitTeamUid).orElse(null);
            if (recruitTeam != null && recruitTeam.getOwnerUid().equals(userUid)) {
                throw new IllegalArgumentException("본인이 운영하는 팀의 게스트 모집에는 신청할 수 없습니다.");
            }
            // 팀 소속 멤버 확인 (승인된 멤버)
            if (teamMemberRepository.existsByTeamUidAndUserUidAndStatus(
                    recruitTeamUid, userUid, TeamMember.MemberStatus.APPROVED)) {
                throw new IllegalArgumentException("소속 팀의 게스트 모집에는 신청할 수 없습니다.");
            }
        }

        GuestApplication application = previous != null ? previous : GuestApplication.builder()
                .recruitmentUid(request.getRecruitmentUid())
                .userUid(userUid)
                .build();
        application.setPosition(request.getPosition());
        application.setAge(request.getAge());
        application.setMessage(request.getMessage());
        application.setStatus(GuestApplication.ApplicationStatus.APPROVED);
        application.setPaymentCompleted(false);
        application.setProcessedDate(null);

        application = applicationRepository.save(application);

        // 즉시 승인이므로 currentGuests 증가
        recruitment.setCurrentGuests(recruitment.getCurrentGuests() + 1);
        if (recruitment.getCurrentGuests() >= recruitment.getMaxGuests()) {
            recruitment.setStatus(GuestRecruitment.RecruitmentStatus.COMPLETED);
        }
        recruitmentRepository.save(recruitment);

        // 참가비가 있으면 캐시 차감
        int fee = recruitment.getFee() != null ? recruitment.getFee() : 0;
        if (fee > 0) {
            Team recruitTeam = teamRepository.findByUid(recruitment.getTeamUid()).orElse(null);
            String recruitTeamName = recruitTeam != null ? recruitTeam.getName() : "";
            CashDto.UseRequest useRequest = CashDto.UseRequest.builder()
                    .amount(fee)
                    .description("게스트 참가비 (" + recruitTeamName + " / " + recruitment.getStadiumName() + ")")
                    .referenceUid(recruitment.getUid())
                    .referenceType("GUEST")
                    .build();
            cashService.use(useRequest, userUid);
        }

        return toApplicationResponse(application);
    }

    /**
     * 게스트 신청 처리
     */
    @Transactional
    public GuestDto.ApplicationResponse processApplication(GuestDto.ProcessRequest request, String ownerUid) {
        GuestApplication application = applicationRepository.findByUid(request.getApplicationUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 신청입니다."));

        GuestRecruitment recruitment = recruitmentRepository.findByUid(application.getRecruitmentUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게스트 모집입니다."));

        Team team = teamRepository.findByUid(recruitment.getTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        // 운영자 권한 확인
        if (!team.getOwnerUid().equals(ownerUid)) {
            throw new IllegalArgumentException("신청 처리 권한이 없습니다.");
        }

        // 신청은 참가비를 내고 즉시 APPROVED가 된다(applyAsGuest). 승인된 신청을 여기서 "거절"하면 환불도 인원 차감도 없이
        // 참가비만 사라지고, 다시 "승인"하면 인원이 또 늘었다 — 대기(PENDING) 건만 처리한다(2026-12-01).
        if (application.getStatus() != GuestApplication.ApplicationStatus.PENDING) {
            throw new IllegalArgumentException("대기 중인 신청만 처리할 수 있습니다.");
        }

        if (request.getApproved()) {
            application.setStatus(GuestApplication.ApplicationStatus.APPROVED);
            recruitment.setCurrentGuests(recruitment.getCurrentGuests() + 1);

            // 모집 완료 확인
            if (recruitment.getCurrentGuests() >= recruitment.getMaxGuests()) {
                recruitment.setStatus(GuestRecruitment.RecruitmentStatus.COMPLETED);
            }
            recruitmentRepository.save(recruitment);
        } else {
            application.setStatus(GuestApplication.ApplicationStatus.REJECTED);
        }

        application = applicationRepository.save(application);
        return toApplicationResponse(application);
    }

    /**
     * 내 게스트 신청 목록 조회
     */
    @Transactional(readOnly = true)
    public List<GuestDto.ApplicationResponse> getMyApplications(String userUid) {
        return applicationRepository.findByUserUid(userUid).stream()
                .map(this::toMyApplicationResponse)
                .collect(Collectors.toList());
    }

    /**
     * 모집의 신청자 목록 조회
     */
    @Transactional(readOnly = true)
    public List<GuestDto.ApplicationResponse> getRecruitmentApplications(String recruitmentUid, String ownerUid) {
        GuestRecruitment recruitment = recruitmentRepository.findByUid(recruitmentUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게스트 모집입니다."));

        Team team = teamRepository.findByUid(recruitment.getTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        if (!team.getOwnerUid().equals(ownerUid)) {
            throw new IllegalArgumentException("조회 권한이 없습니다.");
        }

        return applicationRepository.findByRecruitmentUid(recruitmentUid).stream()
                .map(this::toApplicationResponse)
                .collect(Collectors.toList());
    }

    /**
     * 내 게스트 신청 취소(2026-12-09) — 매치 신청 취소와 같은 기한(경기 N일 전, MatchConfig.cancelDaysBeforeMatch),
     * 낸 참가비 환불, 빈자리만큼 모집 재개, 모집 팀 운영자에게 알림.
     */
    @Transactional
    public void cancelMyApplication(String recruitmentUid, String userUid) {
        // 모집 행 잠금 — 취소 연타 시 두 요청이 같은 순납부액을 보고 두 번 환불하지 않게. 잠금 순서: 모집 → 지갑.
        GuestRecruitment recruitment = recruitmentRepository.findByUidForUpdate(recruitmentUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게스트 모집입니다."));

        GuestApplication application = applicationRepository.findByRecruitmentUidAndUserUid(recruitmentUid, userUid)
                .filter(a -> a.getStatus() == GuestApplication.ApplicationStatus.APPROVED)
                .orElseThrow(() -> new IllegalArgumentException("신청 내역을 찾을 수 없습니다."));

        if (recruitment.getStatus() == GuestRecruitment.RecruitmentStatus.CANCELLED) {
            throw new IllegalArgumentException("이미 취소된 게스트 모집입니다.");
        }

        MatchConfig config = matchConfigRepository.findByUid("default")
                .orElse(MatchConfig.builder().uid("default").cancelDaysBeforeMatch(1).build());
        LocalDate cancelDeadline = LocalDate.now().plusDays(config.getCancelDaysBeforeMatch());
        if (recruitment.getMatchDate() == null || !recruitment.getMatchDate().isAfter(cancelDeadline)) {
            throw new IllegalArgumentException(
                    "취소 기한이 지났습니다. 경기 " + config.getCancelDaysBeforeMatch() + "일 전까지만 취소 가능합니다.");
        }

        String stadiumName = recruitment.getStadiumName() != null ? recruitment.getStadiumName() : "";
        int refundAmount = netPaidByUser(recruitmentUid).getOrDefault(userUid, 0);
        if (refundAmount > 0) {
            cashService.refund(userUid, refundAmount,
                    "게스트 신청 취소 환불 (" + stadiumName + ")", recruitmentUid, "GUEST");
        }

        application.setStatus(GuestApplication.ApplicationStatus.CANCELLED);
        application.setProcessedDate(java.time.LocalDateTime.now());
        applicationRepository.save(application);

        // 빈자리가 생겼으니 정원이 차서 마감된 모집은 다시 모집 중으로
        recruitment.setCurrentGuests(Math.max(0, recruitment.getCurrentGuests() - 1));
        if (recruitment.getStatus() == GuestRecruitment.RecruitmentStatus.COMPLETED
                && recruitment.getCurrentGuests() < recruitment.getMaxGuests()) {
            recruitment.setStatus(GuestRecruitment.RecruitmentStatus.RECRUITING);
        }
        recruitmentRepository.save(recruitment);

        // 모집 팀 운영자에게 알림
        Team team = teamRepository.findByUid(recruitment.getTeamUid()).orElse(null);
        if (team != null && team.getOwnerUid() != null) {
            String userName = userRepository.findByUid(userUid).map(User::getActualName).orElse("게스트");
            notificationService.createNotification(
                    team.getOwnerUid(),
                    Notification.NotificationType.MATCH,
                    "게스트 신청이 취소되었습니다",
                    userName + "님이 " + recruitment.getMatchDate() + " " + stadiumName + " 게스트 신청을 취소했습니다.",
                    recruitmentUid, "GUEST", "/match-detail/" + recruitmentUid + "?type=guest");
        }
    }

    /**
     * 사용자별로 이 게스트 모집에 내고 아직 돌려받지 않은 참가비 (USE 합계 − REFUND 합계).
     * 신청 → 취소(환불) → 재신청 하면 USE가 두 건 남아, USE만 더하면 이미 돌려준 금액까지 또 환불된다.
     */
    private Map<String, Integer> netPaidByUser(String recruitmentUid) {
        Map<String, Integer> net = new HashMap<>();
        for (CashTransaction tx : cashTransactionRepository
                .findByReferenceUidAndReferenceTypeAndType(recruitmentUid, "GUEST", CashTransaction.TransactionType.USE)) {
            net.merge(tx.getUserUid(), tx.getAmount(), Integer::sum);
        }
        for (CashTransaction tx : cashTransactionRepository
                .findByReferenceUidAndReferenceTypeAndType(recruitmentUid, "GUEST", CashTransaction.TransactionType.REFUND)) {
            net.merge(tx.getUserUid(), -tx.getAmount(), Integer::sum);
        }
        return net;
    }

    /** 팀 운영자(ownerUid) 또는 APPROVED OWNER·MANAGER 역할 팀원 */
    private boolean isTeamManager(String teamUid, String userUid) {
        if (teamUid == null || userUid == null) return false;
        Team team = teamRepository.findByUid(teamUid).orElse(null);
        if (team == null) return false;
        if (userUid.equals(team.getOwnerUid())) return true;
        return teamMemberRepository.findByTeamUidAndUserUid(teamUid, userUid)
                .filter(m -> m.getStatus() == TeamMember.MemberStatus.APPROVED)
                .map(m -> m.getRole() == TeamMember.MemberRole.OWNER || m.getRole() == TeamMember.MemberRole.MANAGER)
                .orElse(false);
    }

    private static boolean isActive(GuestApplication.ApplicationStatus status) {
        return status == GuestApplication.ApplicationStatus.APPROVED
                || status == GuestApplication.ApplicationStatus.PENDING;
    }

    /**
     * 게스트 모집 취소 — 승인된 신청자 참가비 환불 + 알림
     */
    @Transactional
    public void cancelRecruitment(String recruitmentUid, String userUid) {
        GuestRecruitment recruitment = recruitmentRepository.findByUid(recruitmentUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게스트 모집입니다."));

        Team team = teamRepository.findByUid(recruitment.getTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        if (!team.getOwnerUid().equals(userUid)) {
            throw new IllegalArgumentException("게스트 모집 취소 권한이 없습니다.");
        }

        doCancelRecruitment(recruitment);
    }

    /**
     * 매치 취소로 인한 게스트 모집 연쇄 취소 — 권한 검증은 매치 취소 쪽에서 이미 수행됨
     */
    @Transactional
    public void cancelRecruitmentForMatch(GuestRecruitment recruitment) {
        entityManager.refresh(recruitment, LockModeType.PESSIMISTIC_WRITE);
        // COMPLETED는 "정원이 다 참"일 뿐 경기 종료가 아니다 — 예전엔 RECRUITING만 취소해서, 게스트가 꽉 찬 모집은
        // 매치가 취소돼도 게스트 참가비가 환불되지 않았다(2026-12-01).
        if (recruitment.getStatus() == GuestRecruitment.RecruitmentStatus.CANCELLED) {
            return;
        }
        doCancelRecruitment(recruitment);
    }

    private void doCancelRecruitment(GuestRecruitment recruitment) {
        // 행 잠금 + 최신값 재조회(2026-12-01) — 호출부가 잠금 없이 읽은 객체라 그대로 쓰면 동시 신청(applyAsGuest)을 못 보고
        // 그 사람만 환불에서 빠지거나, 동시 취소 두 번이 둘 다 환불했다.
        entityManager.refresh(recruitment, LockModeType.PESSIMISTIC_WRITE);
        if (recruitment.getStatus() == GuestRecruitment.RecruitmentStatus.CANCELLED) {
            throw new IllegalArgumentException("이미 취소된 게스트 모집입니다.");
        }
        String recruitmentUid = recruitment.getUid();
        String stadiumName = recruitment.getStadiumName() != null ? recruitment.getStadiumName() : "";
        String matchInfo = recruitment.getMatchDate() + " " + stadiumName;

        // 승인된 신청자 목록 조회
        List<GuestApplication> approvedApps = applicationRepository.findByRecruitmentUidAndStatus(
                recruitmentUid, GuestApplication.ApplicationStatus.APPROVED);

        // 낸 참가비 − 이미 돌려준 금액(신청 취소 후 재신청한 사람의 이중 환불 방지, 2026-12-09)
        Map<String, Integer> refundMap = netPaidByUser(recruitmentUid);

        // 각 신청자 환불 + 알림 + 상태 변경
        for (GuestApplication app : approvedApps) {
            int refundAmount = refundMap.getOrDefault(app.getUserUid(), 0);
            if (refundAmount > 0) {
                cashService.refund(app.getUserUid(), refundAmount,
                        "게스트 모집 취소 환불 (" + stadiumName + ")", recruitmentUid, "GUEST");
            }
            notificationService.createNotification(
                    app.getUserUid(),
                    Notification.NotificationType.MATCH,
                    "게스트 모집이 취소되었습니다",
                    matchInfo + " 게스트 모집이 취소되었습니다." + (refundAmount > 0 ? " 참가비가 환불 처리되었습니다." : ""),
                    recruitmentUid, "GUEST", null);
            app.setStatus(GuestApplication.ApplicationStatus.CANCELLED);
            applicationRepository.save(app);
        }

        recruitment.setStatus(GuestRecruitment.RecruitmentStatus.CANCELLED);
        recruitmentRepository.save(recruitment);
    }

    /**
     * 팀의 게스트 모집 목록 조회 (지난 모집 포함 전체, 최신 경기일 순)
     */
    @Transactional(readOnly = true)
    public List<GuestDto.ListResponse> getTeamRecruitments(String teamUid) {
        List<GuestRecruitment> recruitments = recruitmentRepository.findByTeamUidOrderByMatchDateDesc(teamUid);
        return recruitments.stream()
                .map(this::toListResponse)
                .collect(Collectors.toList());
    }

    private GuestDto.DetailResponse toDetailResponse(GuestRecruitment recruitment) {
        Team team = teamRepository.findByUid(recruitment.getTeamUid()).orElse(null);

        // 참여자 명단 조회 - 매치 신청자 (팀 vs 팀) 먼저 추가
        List<GuestDto.ParticipantInfo> participants = new java.util.ArrayList<>();
        if (recruitment.getMatchUid() != null) {
            List<MatchApplication> matchApps = matchApplicationRepository.findByMatchUidAndStatus(
                    recruitment.getMatchUid(), MatchApplication.ApplicationStatus.APPROVED);
            matchApps.forEach(mApp -> {
                User mUser = userRepository.findById(mApp.getApplicantUserUid()).orElse(null);
                Team mTeam = teamRepository.findByUid(mApp.getApplicantTeamUid()).orElse(null);
                participants.add(GuestDto.ParticipantInfo.builder()
                        .uid(mApp.getApplicantUserUid())
                        .name(mUser != null ? mUser.getActualName() : "알 수 없음")
                        .teamName(mTeam != null ? mTeam.getName() : "")
                        .profileImageUrl(mUser != null ? mUser.getProfileImageUrl() : null)
                        .guest(false)
                        .build());
            });
        }

        // 게스트 신청자 추가
        List<GuestApplication> approvedApps = applicationRepository.findByRecruitmentUidAndStatus(
                recruitment.getUid(), GuestApplication.ApplicationStatus.APPROVED);
        approvedApps.forEach(app -> {
            User user = userRepository.findById(app.getUserUid()).orElse(null);
            participants.add(GuestDto.ParticipantInfo.builder()
                    .uid(app.getUserUid())
                    .name(user != null ? user.getActualName() : "알 수 없음")
                    .teamName("게스트")
                    .profileImageUrl(user != null ? user.getProfileImageUrl() : null)
                    .guest(true)
                    .build());
        });

        // 모집 팀 정보 — 회원 수·평균 나이는 승인된 팀원 기준(만 나이, 생일 없는 팀원 제외)
        Integer teamMemberCount = null;
        Integer teamAverageAge = null;
        if (team != null) {
            List<TeamMember> members = teamMemberRepository.findByTeamUidAndStatus(team.getUid(), TeamMember.MemberStatus.APPROVED);
            teamMemberCount = members.size();
            LocalDate today = LocalDate.now();
            List<Integer> ages = new java.util.ArrayList<>();
            for (TeamMember m : members) {
                User u = userRepository.findById(m.getUserUid()).orElse(null);
                if (u != null && u.getBirth() != null) {
                    ages.add(java.time.Period.between(u.getBirth(), today).getYears());
                }
            }
            if (!ages.isEmpty()) {
                teamAverageAge = (int) Math.round(ages.stream().mapToInt(Integer::intValue).average().orElse(0));
            }
        }
        String teamRegion = team == null ? null
                : ((team.getRegionSido() != null ? team.getRegionSido() : "") + " "
                    + (team.getRegionSigungu() != null ? team.getRegionSigungu() : "")).trim();

        FutsalMatch linkedMatch = recruitment.getMatch();
        // 0은 "나이 무관"을 고른 값 — 팀 연령대로 대체하면 안 된다(값이 아예 없을 때만 팀 값 사용)
        Integer ageGroups = recruitment.getAgeGroups() != null
                ? recruitment.getAgeGroups()
                : (team != null ? team.getAgeGroups() : null);
        Integer genderType = recruitment.getGenderType() != null ? recruitment.getGenderType()
                : (team != null ? team.getGenderType() : null);
        return GuestDto.DetailResponse.builder()
                .uid(recruitment.getUid())
                .teamUid(recruitment.getTeamUid())
                .teamName(team != null ? team.getName() : "")
                .teamLogoUrl(team != null ? team.getLogoFileUid() : null)
                .teamMannerScore(team != null ? team.getMannerScore() : 0.0)
                .durationHours(linkedMatch != null ? linkedMatch.getDurationHours() : null)
                .matchRules(linkedMatch != null ? linkedMatch.getMatchRules() : null)
                .matchStatus(linkedMatch != null ? linkedMatch.getStatus() : null)
                .matchUid(recruitment.getMatchUid())
                .matchDate(recruitment.getMatchDate())
                .matchTime(recruitment.getMatchTime())
                .stadiumName(recruitment.getStadiumName())
                .stadiumAddress(recruitment.getStadiumAddress())
                .regionSido(recruitment.getRegionSido())
                .regionSigungu(recruitment.getRegionSigungu())
                .genderType(genderType)
                .ageGroups(ageGroups)
                .positionType(recruitment.getPositionType())
                .maxGuests(recruitment.getMaxGuests())
                .currentGuests(recruitment.getCurrentGuests())
                .fee(recruitment.getFee())
                .guaranteedMinutes(recruitment.getGuaranteedMinutes())
                .additionalInfo(recruitment.getAdditionalInfo())
                .status(recruitment.getStatus())
                .participants(participants)
                .createdDate(recruitment.getCreatedDate())
                .teamRegion(teamRegion)
                .teamHomeStadium(team != null ? team.getHomeStadium() : null)
                .teamMemberCount(teamMemberCount)
                .teamAverageAge(teamAverageAge)
                .teamGenderType(team != null ? team.getGenderType() : null)
                .teamAgeGroups(team != null ? team.getAgeGroups() : null)
                .teamDescription(team != null ? team.getDescription() : null)
                .build();
    }

    private GuestDto.ListResponse toListResponse(GuestRecruitment recruitment) {
        Team team = teamRepository.findByUid(recruitment.getTeamUid()).orElse(null);
        String region = "";
        if (team != null) {
            region = (team.getRegionSido() != null ? team.getRegionSido() : "")
                    + " " + (team.getRegionSigungu() != null ? team.getRegionSigungu() : "");
        }

        // 매치 포맷 및 팀 참여 인원 계산
        String matchFormat = null;
        int teamMemberCount = 0;
        int maxPlayers = 0;
        if (recruitment.getMatchUid() != null) {
            teamMemberCount = (int) matchApplicationRepository.countByMatchUidAndStatus(
                    recruitment.getMatchUid(),
                    MatchApplication.ApplicationStatus.APPROVED);
            FutsalMatch match = recruitment.getMatch();
            if (match != null) {
                matchFormat = match.getMatchFormat();
                maxPlayers = MatchService.getMaxPlayersByFormat(matchFormat);
            }
        }

        int actualCurrentGuests = (int) applicationRepository.countByRecruitmentUidAndStatus(
                recruitment.getUid(), GuestApplication.ApplicationStatus.APPROVED);

        return GuestDto.ListResponse.builder()
                .uid(recruitment.getUid())
                .teamUid(recruitment.getTeamUid())
                .teamName(team != null ? team.getName() : "")
                .teamLogoUrl(team != null ? team.getLogoFileUid() : null)
                .teamMannerScore(team != null ? team.getMannerScore() : 0.0)
                .matchDate(recruitment.getMatchDate())
                .matchTime(recruitment.getMatchTime())
                .stadiumName(recruitment.getStadiumName())
                .region(region.trim())
                .positionType(recruitment.getPositionType())
                .maxGuests(recruitment.getMaxGuests())
                .currentGuests(actualCurrentGuests)
                .fee(recruitment.getFee())
                .guaranteedMinutes(recruitment.getGuaranteedMinutes())
                .matchFormat(matchFormat)
                .maxPlayers(maxPlayers)
                .teamMemberCount(teamMemberCount)
                .status(recruitment.getStatus())
                .build();
    }

    /** 신청 내역 화면용 — 모집(경기) 정보까지 담는다 */
    private GuestDto.ApplicationResponse toMyApplicationResponse(GuestApplication application) {
        GuestDto.ApplicationResponse res = toApplicationResponse(application);
        recruitmentRepository.findByUid(application.getRecruitmentUid()).ifPresent(r -> {
            res.setMatchDate(r.getMatchDate());
            res.setMatchTime(r.getMatchTime() != null ? r.getMatchTime().toString() : null);
            res.setStadiumName(r.getStadiumName());
            res.setFee(r.getFee());
            res.setRecruitmentStatus(r.getStatus() != null ? r.getStatus().name() : null);
            teamRepository.findByUid(r.getTeamUid()).ifPresent(t -> res.setTeamName(t.getName()));
        });
        return res;
    }

    private GuestDto.ApplicationResponse toApplicationResponse(GuestApplication application) {
        return GuestDto.ApplicationResponse.builder()
                .uid(application.getUid())
                .recruitmentUid(application.getRecruitmentUid())
                .userUid(application.getUserUid())
                .position(application.getPosition())
                .age(application.getAge())
                .status(application.getStatus())
                .paymentCompleted(application.getPaymentCompleted())
                .createdDate(application.getCreatedDate())
                .build();
    }

    private int getMaxPerSide(String matchFormat) {
        if (matchFormat == null) return 5;
        switch (matchFormat) {
            case "FOUR_VS_FOUR": return 4;
            case "FIVE_VS_FIVE": return 5;
            case "SIX_VS_SIX": return 6;
            case "SEVEN_VS_SEVEN": return 7;
            default: return 5;
        }
    }
}
