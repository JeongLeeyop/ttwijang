package com.ttwijang.cms.api.teamfee.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.teamfee.dto.TeamFeeDto;
import com.ttwijang.cms.api.teamfee.repository.TeamFeePaymentRepository;
import com.ttwijang.cms.api.teamfee.repository.TeamFeeSubscriptionRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.config.FeatureFlags;
import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamFeePayment;
import com.ttwijang.cms.entity.TeamFeeSubscription;
import com.ttwijang.cms.entity.TeamMember;
import com.ttwijang.cms.entity.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 팀 월 회비 정기결제(KG이니시스 이니라이트페이 빌링) 서비스.
 *
 * 가입 흐름(2026-08 개편): 회비 있는 팀도 결제 없이 우선 일반 가입 신청(PENDING) → 운영자 승인 시
 * PAYMENT_PENDING으로 전환 + 알림 → 신청자가 마이페이지에서 정기결제 등록을 완료해야(prepareBillingAuth →
 * 이니시스 hidden form 제출 → handleBillingReturn) 비로소 APPROVED로 전환됨(가입 완료).
 * 자세한 내용은 api/teamfee/CLAUDE.md 참고.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeamFeeBillingService {

    private static final DateTimeFormatter PERIOD_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter PERIOD_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final InicisBillingClient inicisBillingClient;
    private final TeamFeeSubscriptionRepository subscriptionRepository;
    private final TeamFeePaymentRepository paymentRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final UserRepository userRepository;
    private final CashService cashService;
    private final NotificationService notificationService;
    private final TeamMembershipCompletionService membershipCompletionService;
    private final FeatureFlags featureFlags;

    @Value("${inicis.billing-return-url}")
    private String billingReturnUrl;

    @Value("${inicis.client-ip}")
    private String clientIp;

    // ─────────────────────────────────────────────
    // 빌키 발급 준비 / returnUrl 처리
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public TeamFeeDto.PrepareResponse prepareBillingAuth(String teamUid, String userUid) {
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (team.getMonthlyFee() == null || team.getMonthlyFee() <= 0) {
            throw new IllegalArgumentException("월 회비가 설정되지 않은 팀입니다.");
        }

        TeamMember member = teamMemberRepository.findByTeamUidAndUserUid(teamUid, userUid)
                .orElseThrow(() -> new IllegalArgumentException("가입 신청 내역이 없습니다. 먼저 가입 신청을 해주세요."));

        boolean firstRegistration = member.getStatus() == TeamMember.MemberStatus.PAYMENT_PENDING;
        boolean resubscribe = member.getStatus() == TeamMember.MemberStatus.APPROVED;
        if (!firstRegistration && !resubscribe) {
            throw new IllegalArgumentException("정기결제를 등록할 수 없는 상태입니다.");
        }

        if (resubscribe) {
            // PENDING(빌키는 있는데 첫 결제 전)도 "등록됨"으로 봐야 함 — 카드를 또 등록시키면
            // 빌키만 여러 개 생기고 첫 결제는 여전히 안 된 상태가 된다. 그 경우는 결제 재시도로 유도.
            boolean alreadyRegistered = subscriptionRepository
                    .findTopByTeamUidAndUserUidOrderByCreatedDateDesc(teamUid, userUid)
                    .map(sub -> sub.getStatus() != TeamFeeSubscription.SubscriptionStatus.CANCELLED)
                    .orElse(false);
            if (alreadyRegistered) {
                throw new IllegalArgumentException("이미 정기결제가 등록되어 있습니다.");
            }
        }

        User user = userRepository.findById(userUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자입니다."));

        String timestamp = inicisBillingClient.nowTimestamp();
        String orderId = inicisBillingClient.getMid() + "_" + timestamp;
        String price = String.valueOf(team.getMonthlyFee());
        String hashData = inicisBillingClient.generateBillKeyRequestHash(price, orderId, timestamp);

        // 제공기간 — 월 회비이므로 한 달 뒤. 공식 데모가 항상 같이 보내는 필드이고, 응답의
        // detailInfo.period에 그대로 반영됨(안 보내면 null). 환금성 상품 심사 대상이라 비워두지 않는다.
        String customData = "{\"period\":\"" + LocalDate.now().plusMonths(1).format(PERIOD_DATE_FORMAT) + "\"}";

        return TeamFeeDto.PrepareResponse.builder()
                .teamUid(teamUid)
                .teamName(team.getName())
                .monthlyFee(team.getMonthlyFee())
                .mid(inicisBillingClient.getMid())
                .orderId(orderId)
                .price(price)
                // 빌키발급 goodName은 40자 제한
                .goodName(truncate(team.getName() + " 월 회비", 40))
                .buyerName(user.getActualName() != null ? user.getActualName() : "회원")
                .buyerEmail(user.getEmail() != null ? user.getEmail() : "noemail@ttwijang.kr")
                .buyerTel(user.getConcatNumber() != null ? user.getConcatNumber() : "01000000000")
                .timestamp(timestamp)
                .hashData(hashData)
                .returnUrl(billingReturnUrl)
                .clientIp(clientIp)
                .url("https://ttwijang.kr")
                .merchantRedirectData(teamUid + "|" + userUid)
                .customData(customData)
                .build();
    }

    private String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    /**
     * 이니시스 이니라이트페이 returnUrl 처리 — 빌키 발급 결과를 받아 구독을 PENDING으로 저장만 한다.
     *
     * ⚠️ 여기서 첫 달 청구를 하면 안 된다. 매뉴얼(manual.inicis.com/pay/bill.html):
     *   "빌키발급결과 페이지 내 빌링승인 API를 연동하실 경우, 결과페이지 새로고침 또는 재호출 시
     *    중복결제 이슈 발생 … 반드시 빌링키발급과 빌링승인 API를 분리하여 연동"
     * 실제로 예전 구현은 호출될 때마다 새 구독 row를 만들어서 moid까지 매번 달라졌고, 그래서
     * 기존 중복 방지(findBySubscriptionUidAndPeriod)가 전혀 걸리지 않아 중복 청구가 가능했다.
     * 첫 청구는 {@link #chargeFirstMonth(String)}로 분리돼 있다.
     */
    @Transactional
    public TeamFeeDto.BillingReturnResult handleBillingReturn(Map<String, String> params) {
        String resultCode = params.get("resultCode");
        if (!"SUCCESS".equalsIgnoreCase(resultCode)) {
            String message = params.getOrDefault("resultMessage", "정기결제 등록에 실패했습니다.");
            log.warn("[TeamFee] 빌키 발급 실패 — resultCode={}, message={}", resultCode, message);
            return TeamFeeDto.BillingReturnResult.builder().success(false).message(message).build();
        }

        String[] parts = params.getOrDefault("merchantRedirectData", "").split("\\|");
        if (parts.length != 2) {
            return failureResult("잘못된 응답입니다.");
        }
        String teamUid = parts[0];
        String userUid = parts[1];

        TeamMember member = teamMemberRepository.findByTeamUidAndUserUid(teamUid, userUid).orElse(null);
        Team team = teamRepository.findByUid(teamUid).orElse(null);
        if (member == null || team == null) {
            return failureResult("가입 신청 내역을 찾을 수 없습니다.");
        }
        if (member.getStatus() != TeamMember.MemberStatus.PAYMENT_PENDING
                && member.getStatus() != TeamMember.MemberStatus.APPROVED) {
            return failureResult("정기결제를 등록할 수 없는 상태입니다.");
        }

        String billKey;
        try {
            billKey = inicisBillingClient.normalizeBillKey(params.get("billkey"));
        } catch (Exception e) {
            log.error("[TeamFee] 빌키 처리 실패 — {}", e.getMessage());
            return failureResult("정기결제 등록에 실패했습니다. 잠시 후 다시 시도해주세요.");
        }

        // 이니시스가 returnUrl을 재전송하거나 사용자가 결제창을 다시 태운 경우, 기존 구독을 재사용해
        // 빌키만 갱신한다. 매번 새 row를 만들면 청구 중복 방지 키(subscriptionUid+period)가 무력화됨.
        TeamFeeSubscription subscription = subscriptionRepository
                .findTopByTeamUidAndUserUidOrderByCreatedDateDesc(teamUid, userUid)
                .filter(sub -> sub.getStatus() != TeamFeeSubscription.SubscriptionStatus.CANCELLED)
                .orElseGet(() -> TeamFeeSubscription.builder()
                        .teamUid(teamUid)
                        .userUid(userUid)
                        .customerKey(userUid + "_" + teamUid)
                        .billingDay(LocalDate.now().getDayOfMonth())
                        .build());

        subscription.setBillingKey(billKey);
        subscription.setCardCompany(params.get("cardCompanyName"));
        subscription.setCardNumberMasked(params.get("cardNumber"));
        if (subscription.getStatus() != TeamFeeSubscription.SubscriptionStatus.ACTIVE) {
            subscription.setStatus(TeamFeeSubscription.SubscriptionStatus.PENDING);
        }
        subscriptionRepository.save(subscription);

        // 첫 청구는 하지 않는다 — 결과 페이지가 /billing/first-charge를 호출한다(매뉴얼 요구사항).
        return TeamFeeDto.BillingReturnResult.builder()
                .success(true)
                .amount(team.getMonthlyFee())
                .teamName(team.getName())
                .build();
    }

    /**
     * 첫 달 청구 — 빌키 발급과 분리된 빌링승인 단계(매뉴얼 요구사항).
     * 결과 페이지가 호출하며, 새로고침으로 여러 번 불려도 이번 달 결제가 이미 있으면 재청구하지 않는다.
     */
    @Transactional
    public TeamFeeDto.BillingReturnResult chargeFirstMonth(String userUid) {
        TeamMember member = teamMemberRepository.findCurrentMembershipByUserUid(userUid)
                .orElseThrow(() -> new IllegalArgumentException("가입 신청 내역이 없습니다."));
        Team team = member.getTeam();

        TeamFeeSubscription subscription = subscriptionRepository
                .findTopByTeamUidAndUserUidOrderByCreatedDateDesc(team.getUid(), userUid)
                .filter(sub -> sub.getStatus() != TeamFeeSubscription.SubscriptionStatus.CANCELLED)
                .orElseThrow(() -> new IllegalArgumentException("등록된 정기결제가 없습니다. 카드를 먼저 등록해주세요."));

        String period = LocalDate.now().format(PERIOD_FORMAT);
        boolean alreadyPaid = paymentRepository
                .findBySubscriptionUidAndPeriod(subscription.getUid(), period)
                .filter(p -> p.getStatus() == TeamFeePayment.PaymentStatus.PAID)
                .isPresent();

        if (!alreadyPaid && !chargeSubscription(subscription, team)) {
            // 구독은 PENDING으로 남겨둔다 — 카드 문제를 고치고 다시 시도할 수 있어야 함.
            return failureResult("첫 결제에 실패했습니다. 카드 정보를 확인해주세요.");
        }

        return activateAfterFirstCharge(subscription, member, team);
    }

    /** 첫 청구 성공 후 공통 처리 — 구독 활성화 + 가입 확정 판정 + 알림. 중복 호출에 안전해야 함. */
    private TeamFeeDto.BillingReturnResult activateAfterFirstCharge(
            TeamFeeSubscription subscription, TeamMember member, Team team) {
        boolean firstJoin = member.getStatus() == TeamMember.MemberStatus.PAYMENT_PENDING;
        boolean wasPending = subscription.getStatus() != TeamFeeSubscription.SubscriptionStatus.ACTIVE;

        subscription.setStatus(TeamFeeSubscription.SubscriptionStatus.ACTIVE);
        subscriptionRepository.save(subscription);

        String teamUid = team.getUid();
        String userUid = subscription.getUserUid();

        // 알림은 상태가 실제로 바뀐 첫 호출에서만 — 새로고침으로 여러 번 불려도 중복 발송되지 않게.
        if (wasPending) {
            if (firstJoin) {
                // 가입비도 있는 팀이면 가입비까지 결제돼야 APPROVED로 전환됨(둘 중 나중에 끝나는 쪽이 확정)
                boolean joined = membershipCompletionService.completeIfAllFeesSettled(teamUid, userUid);
                if (!joined) {
                    notificationService.createNotification(
                            userUid,
                            Notification.NotificationType.SYSTEM,
                            "정기결제 등록 완료 — 가입비 결제가 남았습니다",
                            team.getName() + " 팀 정기결제가 등록되었습니다. 가입비까지 결제하면 가입이 완료됩니다.",
                            subscription.getUid(),
                            "TEAM_FEE",
                            "/team-fee-manage"
                    );
                }
            } else {
                notificationService.createNotification(
                        userUid,
                        Notification.NotificationType.SYSTEM,
                        "정기결제 재등록 완료",
                        team.getName() + " 팀 정기결제가 다시 등록되었습니다.",
                        subscription.getUid(),
                        "TEAM_FEE",
                        "/team-fee-manage"
                );
            }
        }

        return TeamFeeDto.BillingReturnResult.builder()
                .success(true)
                .amount(team.getMonthlyFee())
                .teamName(team.getName())
                .build();
    }

    private TeamFeeDto.BillingReturnResult failureResult(String message) {
        return TeamFeeDto.BillingReturnResult.builder().success(false).message(message).build();
    }

    // ─────────────────────────────────────────────
    // 마이페이지 조회 / 해지
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public TeamFeeDto.StatusResponse getMyStatus(String userUid) {
        TeamFeeDto.StatusResponse.StatusResponseBuilder builder = TeamFeeDto.StatusResponse.builder();

        TeamMember member = teamMemberRepository.findCurrentMembershipByUserUid(userUid).orElse(null);
        if (member == null) {
            return builder.build();
        }

        Team team = member.getTeam();
        if (member.getStatus() == TeamMember.MemberStatus.PAYMENT_PENDING) {
            builder.paymentPending(true)
                    .pendingTeamUid(team.getUid())
                    .pendingTeamName(team.getName())
                    // 가입비 기능이 꺼져 있으면 값이 있어도 감춤 — 프론트는 이 값으로 결제 단계를 그림
                    .pendingJoinFee(featureFlags.isJoinFeeEnabled() ? team.getJoinFee() : null)
                    .pendingMonthlyFee(team.getMonthlyFee())
                    .joinFeeRequired(membershipCompletionService.isJoinFeeRequired(team, userUid))
                    .monthlyFeeRequired(membershipCompletionService.isMonthlyFeeRequired(team, userUid));
        }

        TeamFeeSubscription subscription = subscriptionRepository
                .findTopByTeamUidAndUserUidOrderByCreatedDateDesc(team.getUid(), userUid)
                .orElse(null);

        if (subscription != null) {
            builder.firstChargePending(
                            subscription.getStatus() == TeamFeeSubscription.SubscriptionStatus.PENDING)
                    .teamUid(team.getUid())
                    .subscriptionStatus(subscription.getStatus().name())
                    .teamName(team.getName())
                    .monthlyFee(team.getMonthlyFee())
                    .cardCompany(subscription.getCardCompany())
                    .cardNumberMasked(subscription.getCardNumberMasked())
                    .billingDay(subscription.getBillingDay())
                    .subscribedDate(subscription.getCreatedDate());

            List<TeamFeeDto.PaymentHistoryItem> history = paymentRepository
                    .findTop12BySubscriptionUidOrderByCreatedDateDesc(subscription.getUid())
                    .stream()
                    .map(p -> TeamFeeDto.PaymentHistoryItem.builder()
                            .period(p.getPeriod())
                            .amount(p.getAmount())
                            .status(p.getStatus().name())
                            .paidDate(p.getPaidDate())
                            .failReason(p.getFailReason())
                            .build())
                    .collect(Collectors.toList());
            builder.recentPayments(history);
        }

        return builder.build();
    }

    /**
     * 본인의 정기결제 해지 — 접근 제한(팀 이용 차단)은 걸지 않음(2026-08 기준 범위 제외).
     * 다음 청구부터 자동결제만 중단됨.
     */
    @Transactional
    public void cancelSubscription(String userUid) {
        TeamMember member = teamMemberRepository.findCurrentMembershipByUserUid(userUid)
                .orElseThrow(() -> new IllegalArgumentException("소속된 팀이 없습니다."));
        Team team = member.getTeam();

        TeamFeeSubscription subscription = subscriptionRepository
                .findTopByTeamUidAndUserUidOrderByCreatedDateDesc(team.getUid(), userUid)
                .filter(sub -> sub.getStatus() == TeamFeeSubscription.SubscriptionStatus.ACTIVE)
                .orElseThrow(() -> new IllegalArgumentException("해지할 정기결제가 없습니다."));

        subscription.setStatus(TeamFeeSubscription.SubscriptionStatus.CANCELLED);
        subscriptionRepository.save(subscription);

        notificationService.createNotification(
                userUid,
                Notification.NotificationType.SYSTEM,
                "정기결제 해지 완료",
                team.getName() + " 팀 정기결제가 해지되었습니다. 다음 청구부터 자동결제되지 않습니다.",
                subscription.getUid(),
                "TEAM_FEE",
                "/team-fee-manage"
        );
    }

    // ─────────────────────────────────────────────
    // 매일 정기 청구 배치 (매일 오전 3시 실행 — 정산 배치보다 뒤에 실행)
    // ─────────────────────────────────────────────

    @Scheduled(cron = "0 0 3 * * ?")
    @Transactional
    public void runDailyBilling() {
        sweepPendingFirstCharges();

        int today = LocalDate.now().getDayOfMonth();
        String period = LocalDate.now().format(PERIOD_FORMAT);

        List<TeamFeeSubscription> activeSubscriptions =
                subscriptionRepository.findByStatus(TeamFeeSubscription.SubscriptionStatus.ACTIVE);

        for (TeamFeeSubscription subscription : activeSubscriptions) {
            if (subscription.getBillingDay() == null || subscription.getBillingDay() != today) continue;
            if (paymentRepository.findBySubscriptionUidAndPeriod(subscription.getUid(), period).isPresent()) continue;

            Team team = teamRepository.findByUid(subscription.getTeamUid()).orElse(null);
            if (team == null || team.getMonthlyFee() == null || team.getMonthlyFee() <= 0) continue;

            boolean success = chargeSubscription(subscription, team);
            if (success) {
                log.info("[TeamFee] 정기 청구 성공 — subscriptionUid={}, amount={}",
                        subscription.getUid(), team.getMonthlyFee());
                continue;
            }

            TeamMember member = teamMemberRepository
                    .findByTeamUidAndUserUid(subscription.getTeamUid(), subscription.getUserUid())
                    .orElse(null);
            if (member != null) {
                member.setFeeOverdue(true);
                teamMemberRepository.save(member);
                notificationService.createNotification(
                        member.getUserUid(),
                        Notification.NotificationType.SYSTEM,
                        "월 회비 결제에 실패했습니다",
                        team.getName() + " 팀 월 회비(" + String.format("%,d", team.getMonthlyFee())
                                + "원) 자동결제에 실패했습니다. 카드 정보를 확인해주세요.",
                        subscription.getUid(),
                        "TEAM_FEE",
                        "/team-fee-manage"
                );
            }
        }
    }

    /**
     * 빌키는 발급됐는데 첫 청구가 안 된 채 하루 넘게 방치된 구독을 정리한다.
     *
     * 첫 청구를 결과 페이지에서 하도록 분리했기 때문에(매뉴얼 요구사항), 사용자가 카드 인증 직후
     * 브라우저를 닫으면 PENDING인 채로 남는다. 그대로 두면 가입도 안 되고 청구도 안 되므로
     * 하루 뒤 한 번 청구를 시도하고, 그래도 실패하면 해지 처리하고 알린다.
     */
    private void sweepPendingFirstCharges() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(1);

        for (TeamFeeSubscription subscription
                : subscriptionRepository.findByStatus(TeamFeeSubscription.SubscriptionStatus.PENDING)) {
            if (subscription.getCreatedDate() == null || subscription.getCreatedDate().isAfter(cutoff)) continue;

            Team team = teamRepository.findByUid(subscription.getTeamUid()).orElse(null);
            TeamMember member = teamMemberRepository
                    .findByTeamUidAndUserUid(subscription.getTeamUid(), subscription.getUserUid())
                    .orElse(null);
            if (team == null || member == null || team.getMonthlyFee() == null || team.getMonthlyFee() <= 0) continue;

            if (chargeSubscription(subscription, team)) {
                activateAfterFirstCharge(subscription, member, team);
                log.info("[TeamFee] 미완료 첫 청구 배치 처리 성공 — subscriptionUid={}", subscription.getUid());
                continue;
            }

            subscription.setStatus(TeamFeeSubscription.SubscriptionStatus.CANCELLED);
            subscriptionRepository.save(subscription);
            notificationService.createNotification(
                    subscription.getUserUid(),
                    Notification.NotificationType.SYSTEM,
                    "정기결제 등록이 취소되었습니다",
                    team.getName() + " 팀 첫 회비 결제에 실패해 정기결제 등록이 취소되었습니다. "
                            + "카드 정보를 확인 후 다시 등록해주세요.",
                    subscription.getUid(),
                    "TEAM_FEE",
                    "/team-fee-manage"
            );
        }
    }

    // ─────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────

    /** 실제 청구 실행 + TeamFeePayment/CashTransaction 기록. 성공 여부만 반환하고 예외를 던지지 않음(호출부가 후속 처리 결정). */
    private boolean chargeSubscription(TeamFeeSubscription subscription, Team team) {
        String period = LocalDate.now().format(PERIOD_FORMAT);
        String moid = "teamfee-" + subscription.getUid() + "-" + period;

        User user = userRepository.findById(subscription.getUserUid()).orElse(null);
        String buyerName = user != null && user.getActualName() != null ? user.getActualName() : "회원";
        String buyerEmail = user != null && user.getEmail() != null ? user.getEmail() : "noemail@ttwijang.kr";
        String buyerTel = user != null && user.getConcatNumber() != null ? user.getConcatNumber() : "01000000000";

        // 같은 달에 두 번 청구를 시도하면(실패 후 재시도) row를 새로 만들면 안 된다 —
        // findBySubscriptionUidAndPeriod가 단건 조회라 중복 row가 생기는 순간 이후 조회가 전부 터진다.
        TeamFeePayment payment = paymentRepository
                .findBySubscriptionUidAndPeriod(subscription.getUid(), period)
                .orElseGet(() -> TeamFeePayment.builder()
                        .subscriptionUid(subscription.getUid())
                        .teamUid(subscription.getTeamUid())
                        .userUid(subscription.getUserUid())
                        .period(period)
                        .build());
        payment.setAmount(team.getMonthlyFee());

        try {
            String tid = inicisBillingClient.chargeBillingKey(
                    subscription.getBillingKey(), moid, team.getMonthlyFee(),
                    buyerName, buyerEmail, buyerTel, team.getName() + " 월 회비");

            payment.setStatus(TeamFeePayment.PaymentStatus.PAID);
            payment.setTossPaymentKey(tid);
            payment.setPaidDate(LocalDateTime.now());
            payment.setFailReason(null);
            paymentRepository.save(payment);

            cashService.recordTeamFeePayment(subscription.getUserUid(), team.getMonthlyFee(),
                    CashTransaction.TransactionType.TEAM_FEE,
                    team.getName() + " 월 회비", subscription.getUid(), tid,
                    CashTransaction.TransactionStatus.COMPLETED);

            return true;
        } catch (Exception e) {
            log.error("[TeamFee] 청구 실패 — subscriptionUid={}, error={}", subscription.getUid(), e.getMessage());

            payment.setStatus(TeamFeePayment.PaymentStatus.FAILED);
            payment.setFailReason(e.getMessage());
            paymentRepository.save(payment);

            cashService.recordTeamFeePayment(subscription.getUserUid(), team.getMonthlyFee(),
                    CashTransaction.TransactionType.TEAM_FEE,
                    team.getName() + " 월 회비 (실패)", subscription.getUid(), null,
                    CashTransaction.TransactionStatus.FAILED);

            return false;
        }
    }
}
