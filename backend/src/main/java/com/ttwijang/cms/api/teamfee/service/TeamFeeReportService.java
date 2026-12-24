package com.ttwijang.cms.api.teamfee.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.settlement.dto.SettlementDto;
import com.ttwijang.cms.api.settlement.repository.SettlementRepository;
import com.ttwijang.cms.api.settlement.service.SettlementService;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.teamfee.dto.TeamFeeDto;
import com.ttwijang.cms.api.teamfee.repository.TeamFeePaymentRepository;
import com.ttwijang.cms.api.teamfee.repository.TeamFeeSubscriptionRepository;
import com.ttwijang.cms.config.FeatureFlags;
import com.ttwijang.cms.entity.Settlement;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamFeePayment;
import com.ttwijang.cms.entity.TeamMember;

import lombok.RequiredArgsConstructor;

/**
 * 팀 운영자용 회비 현황·월별 수입 조회 (팀 설정 > 회비·회원 관리).
 * 월별 수입은 관리자 정산과 숫자가 같도록 SettlementService의 집계를 그대로 재사용한다.
 */
@Service
@RequiredArgsConstructor
public class TeamFeeReportService {

    private static final DateTimeFormatter PERIOD_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamFeeSubscriptionRepository teamFeeSubscriptionRepository;
    private final TeamFeePaymentRepository teamFeePaymentRepository;
    private final TeamJoinFeeService teamJoinFeeService;
    private final SettlementService settlementService;
    private final SettlementRepository settlementRepository;
    private final FeatureFlags featureFlags;

    /** 팀원별 가입비·월 회비 납부 현황 — 결제 대기(PAYMENT_PENDING) 회원도 포함 */
    @Transactional(readOnly = true)
    public List<TeamFeeDto.MemberFeeStatus> getMemberFeeStatus(String teamUid, String ownerUid) {
        Team team = getOwnedTeam(teamUid, ownerUid);
        boolean hasJoinFee = featureFlags.isJoinFeeEnabled() && team.getJoinFee() != null && team.getJoinFee() > 0;
        boolean hasMonthlyFee = team.getMonthlyFee() != null && team.getMonthlyFee() > 0;
        String currentPeriod = LocalDate.now().format(PERIOD_FORMAT);

        return teamMemberRepository.findWithUserByTeamUidAndStatusIn(teamUid, Arrays.asList(
                        TeamMember.MemberStatus.APPROVED,
                        TeamMember.MemberStatus.LEAVE_PENDING,
                        TeamMember.MemberStatus.PAYMENT_PENDING))
                .stream()
                // 운영자 → 매니저 → 일반 회원, 같은 역할은 가입 순
                .sorted(java.util.Comparator
                        .comparing((TeamMember m) -> m.getRole() == null ? 9 : m.getRole().ordinal())
                        .thenComparing(TeamMember::getCreatedDate, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .map(member -> {
                    String userUid = member.getUserUid();
                    TeamFeeDto.MemberFeeStatus.MemberFeeStatusBuilder builder = TeamFeeDto.MemberFeeStatus.builder()
                            .userUid(userUid)
                            .role(member.getRole() != null ? member.getRole().name() : null)
                            .status(member.getStatus().name())
                            .joinedDate(member.getCreatedDate());
                    if (member.getUser() != null) {
                        builder.userName(member.getUser().getActualName())
                                .profileImageUrl(member.getUser().getProfileImageUrl());
                    }
                    if (hasJoinFee) {
                        builder.joinFeePaid(teamJoinFeeService.isJoinFeePaid(userUid, teamUid));
                    }
                    if (hasMonthlyFee) {
                        builder.subscriptionStatus(teamFeeSubscriptionRepository
                                .findTopByTeamUidAndUserUidOrderByCreatedDateDesc(teamUid, userUid)
                                .map(sub -> sub.getStatus().name())
                                .orElse("NONE"));
                        builder.currentMonthPaid(teamFeePaymentRepository.existsByTeamUidAndUserUidAndPeriodAndStatus(
                                teamUid, userUid, currentPeriod, TeamFeePayment.PaymentStatus.PAID));
                        teamFeePaymentRepository.findTopByTeamUidAndUserUidAndStatusOrderByPaidDateDesc(
                                        teamUid, userUid, TeamFeePayment.PaymentStatus.PAID)
                                .ifPresent(p -> builder.lastPaidDate(p.getPaidDate()).lastPaidAmount(p.getAmount()));
                    }
                    return builder.build();
                })
                .collect(Collectors.toList());
    }

    /** 월별 수입(가입비·월 회비·매치 참가비·광고비) — 정산 기준, 수수료·실지급액 포함 */
    @Transactional(readOnly = true)
    public TeamFeeDto.MonthlyReport getMonthlyReport(String teamUid, String period, String ownerUid) {
        getOwnedTeam(teamUid, ownerUid);
        if (period == null || !period.matches("\\d{4}-\\d{2}")) {
            throw new IllegalArgumentException("조회 월 형식이 올바르지 않습니다. (YYYY-MM)");
        }

        List<SettlementDto.ItemResponse> items = settlementService.getModalItems(teamUid, period);
        Optional<Settlement> settlement = settlementRepository.findByTeamUidAndPeriod(teamUid, period);
        String settlementStatus = settlement.map(s -> s.getStatus().name()).orElse("NONE");
        long gross = sum(items, null);

        TeamFeeDto.MonthlyReport.MonthlyReportBuilder builder = TeamFeeDto.MonthlyReport.builder();
        if (settlement.isPresent()) {
            // 정산서가 있으면 그때 확정된 수수료 그대로 (이후 설정이 바뀌어도 변하지 않음)
            Settlement s = settlement.get();
            builder.feeRate(s.getFeeRate())
                    .feeAmount(s.getFeeAmount() != null ? s.getFeeAmount().longValue() : 0L)
                    .transferFee(s.getTransferFee() != null ? s.getTransferFee().longValue() : 0L)
                    .payoutAmount(s.getTotalAmount().longValue());
        } else {
            SettlementService.Fee fee = settlementService.estimateFee(gross);
            builder.feeRate(fee.rate)
                    .feeAmount((long) fee.feeAmount)
                    .transferFee(gross > 0 ? (long) fee.transferFee : 0L)
                    .payoutAmount(Math.max(0L, gross - fee.feeAmount - (gross > 0 ? fee.transferFee : 0)));
        }

        return builder
                .period(period)
                .totalAmount(gross)
                .joinFeeAmount(sum(items, "JOIN_FEE"))
                .joinFeeCount(count(items, "JOIN_FEE"))
                .monthlyFeeAmount(sum(items, "MONTHLY_FEE"))
                .monthlyFeeCount(count(items, "MONTHLY_FEE"))
                .matchAmount(sum(items, "MATCH"))
                .matchCount(count(items, "MATCH"))
                .sponsorshipAmount(sum(items, "SPONSORSHIP"))
                .sponsorshipCount(count(items, "SPONSORSHIP"))
                .settlementDays(settlementService.getConfig().getSettlementDays())
                .settlementStatus(settlementStatus)
                .payoutDate(settlement.map(Settlement::getPayoutDate).orElse(null))
                .items(items)
                .build();
    }

    private Team getOwnedTeam(String teamUid, String ownerUid) {
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (!team.getOwnerUid().equals(ownerUid)) {
            throw new IllegalArgumentException("권한이 없습니다.");
        }
        return team;
    }

    private long sum(List<SettlementDto.ItemResponse> items, String itemType) {
        return items.stream()
                .filter(i -> itemType == null || itemType.equals(i.getItemType()))
                .mapToLong(i -> i.getAmount() != null ? i.getAmount() : 0)
                .sum();
    }

    private long count(List<SettlementDto.ItemResponse> items, String itemType) {
        return items.stream().filter(i -> itemType.equals(i.getItemType())).count();
    }
}
