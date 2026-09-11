package com.ttwijang.cms.api.teamfee.service;

import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.payment.repository.PaymentRequestRepository;
import com.ttwijang.cms.api.payment.service.InicisCheckoutService;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.config.FeatureFlags;
import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.PaymentRequest;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamMember;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 팀 가입비(1회성) 결제 — KG이니시스 INIpay PRO 일반결제창(카드/간편결제 통합)을 그대로 사용.
 * 월 회비(정기결제, {@link TeamFeeBillingService})와는 결제 모듈 자체가 다름.
 *
 * 납부 여부는 별도 테이블 없이 PaymentRequest(purpose=TEAM_JOIN_FEE, status=1)를 단일 원천으로 판단.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeamJoinFeeService {

    private final InicisCheckoutService inicisCheckoutService;
    private final PaymentRequestRepository paymentRequestRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final CashService cashService;
    private final TeamMembershipCompletionService membershipCompletionService;
    private final FeatureFlags featureFlags;

    /**
     * 가입비 결제창 파라미터 생성. 금액은 반드시 팀 설정값을 서버에서 조회해 사용(클라이언트 금액 신뢰 금지).
     */
    @Transactional
    public Map<String, Object> prepareJoinFeePayment(String teamUid, String userUid) throws Exception {
        if (!featureFlags.isJoinFeeEnabled()) {
            throw new IllegalArgumentException("현재 가입비 결제를 이용할 수 없습니다.");
        }

        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (team.getJoinFee() == null || team.getJoinFee() <= 0) {
            throw new IllegalArgumentException("가입비가 설정되지 않은 팀입니다.");
        }

        TeamMember member = teamMemberRepository.findByTeamUidAndUserUid(teamUid, userUid)
                .orElseThrow(() -> new IllegalArgumentException("가입 신청 내역이 없습니다."));
        if (member.getStatus() != TeamMember.MemberStatus.PAYMENT_PENDING) {
            throw new IllegalArgumentException("가입비를 결제할 수 없는 상태입니다.");
        }
        if (isJoinFeePaid(userUid, teamUid)) {
            throw new IllegalArgumentException("이미 가입비를 결제하셨습니다.");
        }

        return inicisCheckoutService.prepare(
                team.getName() + " 가입비", team.getJoinFee(), userUid,
                PaymentRequest.PaymentPurpose.TEAM_JOIN_FEE, teamUid);
    }

    public boolean isJoinFeePaid(String userUid, String teamUid) {
        return paymentRequestRepository.existsByUserUidAndPurposeAndReferenceUidAndStatus(
                userUid, PaymentRequest.PaymentPurpose.TEAM_JOIN_FEE, teamUid, 1);
    }

    /**
     * 가입비 결제 승인 완료 후처리 — 결제 승인이 끝난 뒤 InicisPaymentServiceImpl이 호출.
     * (PaymentRequest.status=1 반영은 호출부에서 이미 처리됨)
     */
    @Transactional
    public void completeJoinFeePayment(PaymentRequest paymentRequest, String tid) {
        String teamUid = paymentRequest.getReferenceUid();
        String userUid = paymentRequest.getUserUid();

        Team team = teamRepository.findByUid(teamUid).orElse(null);
        String teamName = team != null ? team.getName() : "팀";

        cashService.recordTeamFeePayment(userUid, paymentRequest.getAmount(),
                CashTransaction.TransactionType.TEAM_JOIN_FEE,
                teamName + " 가입비", teamUid, tid, CashTransaction.TransactionStatus.COMPLETED);

        if (team != null) {
            membershipCompletionService.completeIfAllFeesSettled(teamUid, userUid);
        }
    }
}
