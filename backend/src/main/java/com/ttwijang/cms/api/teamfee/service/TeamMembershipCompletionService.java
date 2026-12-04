package com.ttwijang.cms.api.teamfee.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.cash.repository.CashTransactionRepository;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.teamfee.repository.TeamFeeSubscriptionRepository;
import com.ttwijang.cms.config.FeatureFlags;
import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamFeeSubscription;
import com.ttwijang.cms.entity.TeamMember;

import javax.persistence.EntityManager;
import javax.persistence.LockModeType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 가입비(1회성)와 월 회비(정기결제)가 각각 별도 결제 단계라서, 두 단계가 모두 끝났을 때만
 * PAYMENT_PENDING → APPROVED로 전환해야 함. 가입비 결제 완료 시점과 정기결제 등록 완료 시점
 * 어느 쪽이 먼저 끝날지 알 수 없으므로, 양쪽이 공통으로 호출하는 판정 로직을 여기에 둠.
 *
 * 가입비 납부 여부를 TeamJoinFeeService가 아니라 CashTransactionRepository로 직접 확인하는 이유는
 * TeamJoinFeeService가 이 서비스를 주입받기 때문(순환 참조 방지).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeamMembershipCompletionService {

    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamFeeSubscriptionRepository subscriptionRepository;
    private final CashTransactionRepository cashTransactionRepository;
    private final NotificationService notificationService;
    private final FeatureFlags featureFlags;
    private final EntityManager entityManager;

    /**
     * 필요한 결제가 모두 끝났으면 가입을 확정(APPROVED + memberCount 증가 + 알림).
     * 아직 남은 단계가 있으면 아무것도 하지 않음.
     *
     * @return 이번 호출로 가입이 확정되었으면 true
     */
    @Transactional
    public boolean completeIfAllFeesSettled(String teamUid, String userUid) {
        TeamMember member = teamMemberRepository.findByTeamUidAndUserUid(teamUid, userUid).orElse(null);
        if (member == null) {
            return false;
        }
        // 잠금 + 최신값으로 다시 읽는다(2026-12-03). 호출부(첫 달 청구·가입비)가 같은 요청에서 회원을 먼저 읽어 두면(open-in-view)
        // 옛 객체가 그대로 와서, 동시에 두 번 불리면 둘 다 PAYMENT_PENDING을 보고 memberCount를 두 번 올렸다.
        entityManager.refresh(member, LockModeType.PESSIMISTIC_WRITE);
        if (member.getStatus() != TeamMember.MemberStatus.PAYMENT_PENDING) {
            return false;
        }

        Team team = teamRepository.findByUid(teamUid).orElse(null);
        if (team == null) {
            return false;
        }

        if (isJoinFeeRequired(team, userUid) || isMonthlyFeeRequired(team, userUid)) {
            return false;
        }

        member.setStatus(TeamMember.MemberStatus.APPROVED);
        teamMemberRepository.save(member);
        team.setMemberCount(team.getMemberCount() + 1);
        teamRepository.save(team);

        notificationService.createNotification(
                userUid,
                Notification.NotificationType.TEAM,
                "팀 가입 완료",
                team.getName() + " 팀 가입이 완료되었습니다!",
                team.getUid(),
                "TEAM",
                "/team/" + team.getTeamCode()
        );
        return true;
    }

    /** 가입비가 설정된 팀인데 아직 납부 전이면 true */
    public boolean isJoinFeeRequired(Team team, String userUid) {
        // 가입비 기능이 꺼져 있으면 이미 joinFee가 설정된 팀이라도 요구하지 않음 —
        // 그러지 않으면 결제할 방법이 없는데 PAYMENT_PENDING에서 영영 못 벗어남
        if (!featureFlags.isJoinFeeEnabled()) {
            return false;
        }
        if (team.getJoinFee() == null || team.getJoinFee() <= 0) {
            return false;
        }
        return !cashTransactionRepository.existsByUserUidAndTypeAndReferenceTypeAndReferenceUid(
                userUid, CashTransaction.TransactionType.USE,
                TeamJoinFeeService.REFERENCE_TYPE, team.getUid());
    }

    /** 월 회비가 설정된 팀인데 아직 정기결제 등록 전이면 true */
    public boolean isMonthlyFeeRequired(Team team, String userUid) {
        if (team.getMonthlyFee() == null || team.getMonthlyFee() <= 0) {
            return false;
        }
        return !subscriptionRepository
                .findTopByTeamUidAndUserUidOrderByCreatedDateDesc(team.getUid(), userUid)
                .map(sub -> sub.getStatus() == TeamFeeSubscription.SubscriptionStatus.ACTIVE)
                .orElse(false);
    }
}
