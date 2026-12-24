package com.ttwijang.cms.api.teamfee.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.cash.dto.CashDto;
import com.ttwijang.cms.api.cash.repository.CashTransactionRepository;
import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.config.FeatureFlags;
import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamMember;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 팀 가입비(1회성) 결제 — 보유 캐시(포인트)에서 차감한다.
 *
 * 2026-09 이전에는 이니시스 일반결제창(카드/간편결제)으로 즉시 결제했으나, 매치·리그·게스트
 * 참가비가 모두 캐시 차감인데 가입비만 카드 결제라 예외적이었고, 일반결제 계약이 끝나야만 켤 수
 * 있어 기능 자체가 막혀 있었다(이니시스: "일반결제와 포인트충전 계약은 동시 진행 불가").
 * 캐시 차감으로 바꾸면서 그 의존이 사라졌다 — 결제창/콜백/PaymentRequest 없이 이 서비스 안에서 끝난다.
 *
 * 납부 여부는 별도 테이블 없이 CashTransaction(USE + referenceType='TEAM_JOIN_FEE' + referenceUid=teamUid)을
 * 단일 원천으로 판단한다.
 *
 * 월 회비({@link TeamFeeBillingService})는 여전히 카드 정기결제 — 매월 자동 청구라 잔액 부족 시
 * 실패가 잦아지고, PG 심사가 걸린 상품이라 캐시로 바꾸지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeamJoinFeeService {

    /** 가입비 거래를 식별하는 referenceType — 정산 집계(SettlementRepository)도 이 값으로 가입비를 찾는다. */
    public static final String REFERENCE_TYPE = "TEAM_JOIN_FEE";

    private final CashService cashService;
    private final CashTransactionRepository cashTransactionRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamMembershipCompletionService membershipCompletionService;
    private final FeatureFlags featureFlags;

    /**
     * 가입비 결제(캐시 차감). 금액은 반드시 팀 설정값을 서버에서 조회해 사용(클라이언트 금액 신뢰 금지).
     * 잔액이 부족하면 CashService가 "잔액이 부족합니다"로 막으며, 이때 가입 상태는 그대로 유지된다.
     *
     * 중복 결제 방지: 회원 row를 잠그고(FOR UPDATE) READ_COMMITTED로 납부 여부를 본다. 잠금이 없으면
     * 버튼 연타로 동시에 들어온 두 요청이 둘 다 "미납"을 보고 캐시를 두 번 차감한다. RC인 이유는
     * 월 회비 청구(TeamFeeBillingService.inChargeTransaction)와 같다 — 잠금 해제 후 최신 커밋을 봐야 함.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void payJoinFee(String teamUid, String userUid) {
        if (!featureFlags.isJoinFeeEnabled()) {
            throw new IllegalArgumentException("현재 가입비 결제를 이용할 수 없습니다.");
        }

        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (team.getJoinFee() == null || team.getJoinFee() <= 0) {
            throw new IllegalArgumentException("가입비가 설정되지 않은 팀입니다.");
        }

        TeamMember member = teamMemberRepository.findByTeamUidAndUserUidForUpdate(teamUid, userUid)
                .orElseThrow(() -> new IllegalArgumentException("가입 신청 내역이 없습니다."));
        if (member.getStatus() != TeamMember.MemberStatus.PAYMENT_PENDING) {
            throw new IllegalArgumentException("가입비를 결제할 수 없는 상태입니다.");
        }
        if (isJoinFeePaid(userUid, teamUid)) {
            throw new IllegalArgumentException("이미 가입비를 결제하셨습니다.");
        }

        cashService.use(CashDto.UseRequest.builder()
                .amount(team.getJoinFee())
                .description(team.getName() + " 가입비")
                .referenceUid(teamUid)
                .referenceType(REFERENCE_TYPE)
                .build(), userUid);

        log.info("[TeamFee] 가입비 결제 완료 — teamUid={}, userUid={}, amount={}",
                teamUid, userUid, team.getJoinFee());

        // 월 회비도 있는 팀이면 정기결제까지 끝나야 APPROVED로 전환됨(둘 중 나중에 끝나는 쪽이 확정)
        membershipCompletionService.completeIfAllFeesSettled(teamUid, userUid);
    }

    public boolean isJoinFeePaid(String userUid, String teamUid) {
        return cashTransactionRepository.existsByUserUidAndTypeAndReferenceTypeAndReferenceUid(
                userUid, CashTransaction.TransactionType.USE, REFERENCE_TYPE, teamUid);
    }
}
