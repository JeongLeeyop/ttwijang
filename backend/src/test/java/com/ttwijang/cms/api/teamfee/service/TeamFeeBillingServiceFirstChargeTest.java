package com.ttwijang.cms.api.teamfee.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.teamfee.dto.TeamFeeDto;
import com.ttwijang.cms.api.teamfee.repository.TeamFeePaymentRepository;
import com.ttwijang.cms.api.teamfee.repository.TeamFeeSubscriptionRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.config.FeatureFlags;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamFeePayment;
import com.ttwijang.cms.entity.TeamFeeSubscription;
import com.ttwijang.cms.entity.TeamMember;

/**
 * 첫 달 청구의 중복 방지 검증.
 *
 * 이니시스 매뉴얼(manual.inicis.com/pay/bill.html)이 "빌링키발급과 빌링승인 API를 반드시 분리하여
 * 연동"하라고 요구하는 이유가 결과 페이지 새로고침 시 중복결제이므로, 분리한 첫 청구 엔드포인트가
 * 여러 번 불려도 실제 청구는 한 번만 나가야 한다. 사용자 돈이 직접 걸린 부분이라 테스트로 고정한다.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TeamFeeBillingServiceFirstChargeTest {

    private static final String TEAM_UID = "team-1";
    private static final String USER_UID = "user-1";
    private static final int MONTHLY_FEE = 10000;

    @Mock private InicisBillingClient inicisBillingClient;
    @Mock private TeamFeeSubscriptionRepository subscriptionRepository;
    @Mock private TeamFeePaymentRepository paymentRepository;
    @Mock private TeamRepository teamRepository;
    @Mock private TeamMemberRepository teamMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private CashService cashService;
    @Mock private NotificationService notificationService;
    @Mock private TeamMembershipCompletionService membershipCompletionService;
    @Mock private FeatureFlags featureFlags;

    private TeamFeeBillingService service;
    private TeamFeeSubscription subscription;

    @BeforeEach
    void setUp() {
        service = new TeamFeeBillingService(inicisBillingClient, subscriptionRepository, paymentRepository,
                teamRepository, teamMemberRepository, userRepository, cashService, notificationService,
                membershipCompletionService, featureFlags);

        Team team = Team.builder().uid(TEAM_UID).name("테스트팀").monthlyFee(MONTHLY_FEE).build();
        TeamMember member = TeamMember.builder()
                .teamUid(TEAM_UID).userUid(USER_UID)
                .status(TeamMember.MemberStatus.PAYMENT_PENDING).team(team)
                .build();
        subscription = TeamFeeSubscription.builder()
                .uid("sub-1").teamUid(TEAM_UID).userUid(USER_UID)
                .billingKey("billkey").billingDay(15)
                .status(TeamFeeSubscription.SubscriptionStatus.PENDING)
                .build();

        when(teamMemberRepository.findCurrentMembershipByUserUid(USER_UID)).thenReturn(Optional.of(member));
        when(subscriptionRepository.findTopByTeamUidAndUserUidOrderByCreatedDateDesc(TEAM_UID, USER_UID))
                .thenReturn(Optional.of(subscription));
        when(userRepository.findById(USER_UID)).thenReturn(Optional.empty());
    }

    private String currentPeriod() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
    }

    @Test
    @DisplayName("이번 달 결제가 이미 있으면 이니시스에 다시 청구하지 않는다")
    void doesNotChargeTwiceWhenAlreadyPaid() {
        when(paymentRepository.findBySubscriptionUidAndPeriod("sub-1", currentPeriod()))
                .thenReturn(Optional.of(TeamFeePayment.builder()
                        .subscriptionUid("sub-1").period(currentPeriod())
                        .status(TeamFeePayment.PaymentStatus.PAID).build()));

        TeamFeeDto.BillingReturnResult result = service.chargeFirstMonth(USER_UID);

        assertThat(result.isSuccess()).isTrue();
        verify(inicisBillingClient, never())
                .chargeBillingKey(anyString(), anyString(), anyInt(), any(), any(), any(), any());
        assertThat(subscription.getStatus()).isEqualTo(TeamFeeSubscription.SubscriptionStatus.ACTIVE);
    }

    @Test
    @DisplayName("결과 페이지를 여러 번 새로고침해도 실제 청구는 한 번만 나간다")
    void chargesOnlyOnceAcrossRepeatedCalls() {
        when(inicisBillingClient.chargeBillingKey(anyString(), anyString(), anyInt(), any(), any(), any(), any()))
                .thenReturn("tid-1");

        // 1회차: 결제 이력 없음 → 청구가 나가고, 그 결과로 PAID 이력이 생긴다
        when(paymentRepository.findBySubscriptionUidAndPeriod("sub-1", currentPeriod()))
                .thenReturn(Optional.empty());
        assertThat(service.chargeFirstMonth(USER_UID).isSuccess()).isTrue();

        // 2~3회차: 새로고침 — 이미 PAID 이력이 있는 상태
        when(paymentRepository.findBySubscriptionUidAndPeriod("sub-1", currentPeriod()))
                .thenReturn(Optional.of(TeamFeePayment.builder()
                        .subscriptionUid("sub-1").period(currentPeriod())
                        .status(TeamFeePayment.PaymentStatus.PAID).build()));
        service.chargeFirstMonth(USER_UID);
        service.chargeFirstMonth(USER_UID);

        verify(inicisBillingClient, times(1))
                .chargeBillingKey(anyString(), anyString(), anyInt(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("실패 후 재시도해도 같은 달 결제 이력 row를 새로 만들지 않는다")
    void reusesPaymentRowOnRetryWithinSamePeriod() {
        // findBySubscriptionUidAndPeriod가 단건(Optional) 조회라, 같은 달에 row가 둘 생기면
        // 그 다음 조회부터 전부 터진다. 실패 후 재시도가 가능해졌으므로 반드시 갱신이어야 함.
        TeamFeePayment existingFailure = TeamFeePayment.builder()
                .subscriptionUid("sub-1").period(currentPeriod())
                .status(TeamFeePayment.PaymentStatus.FAILED).failReason("카드 한도 초과").build();
        when(paymentRepository.findBySubscriptionUidAndPeriod("sub-1", currentPeriod()))
                .thenReturn(Optional.of(existingFailure));
        when(inicisBillingClient.chargeBillingKey(anyString(), anyString(), anyInt(), any(), any(), any(), any()))
                .thenReturn("tid-1");

        service.chargeFirstMonth(USER_UID);

        ArgumentCaptor<TeamFeePayment> saved = ArgumentCaptor.forClass(TeamFeePayment.class);
        verify(paymentRepository).save(saved.capture());
        assertThat(saved.getValue()).isSameAs(existingFailure);
        assertThat(saved.getValue().getStatus()).isEqualTo(TeamFeePayment.PaymentStatus.PAID);
        assertThat(saved.getValue().getFailReason()).isNull();
    }

    @Test
    @DisplayName("청구 실패 시 구독은 PENDING으로 남아 재시도할 수 있어야 한다")
    void keepsPendingOnFailureSoUserCanRetry() {
        when(paymentRepository.findBySubscriptionUidAndPeriod("sub-1", currentPeriod()))
                .thenReturn(Optional.empty());
        when(inicisBillingClient.chargeBillingKey(anyString(), anyString(), anyInt(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("카드 한도 초과"));

        TeamFeeDto.BillingReturnResult result = service.chargeFirstMonth(USER_UID);

        assertThat(result.isSuccess()).isFalse();
        assertThat(subscription.getStatus()).isEqualTo(TeamFeeSubscription.SubscriptionStatus.PENDING);
    }
}
