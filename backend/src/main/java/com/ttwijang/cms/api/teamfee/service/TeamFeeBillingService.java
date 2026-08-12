package com.ttwijang.cms.api.teamfee.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.team.dto.TeamMemberDto;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.team.service.TeamService;
import com.ttwijang.cms.api.teamfee.dto.TeamFeeDto;
import com.ttwijang.cms.api.teamfee.repository.TeamFeePaymentRepository;
import com.ttwijang.cms.api.teamfee.repository.TeamFeeSubscriptionRepository;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamFeePayment;
import com.ttwijang.cms.entity.TeamFeeSubscription;
import com.ttwijang.cms.entity.TeamMember;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 팀 월 회비 정기결제(Toss 빌링) 서비스
 * 카드 등록(빌링키 발급) → 첫 달 즉시 청구 → 가입 신청 제출, 이후 매일 배치로 청구일 도래한 구독을 정기 청구
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeamFeeBillingService {

    private static final String TOSS_BILLING_ISSUE_URL = "https://api.tosspayments.com/v1/billing/authorizations/issue";
    private static final String TOSS_BILLING_CHARGE_URL = "https://api.tosspayments.com/v1/billing/%s";

    @Value("${toss.secret-key}")
    private String tossSecretKey;

    private final WebClient webClient = WebClient.builder().build();
    private final TeamFeeSubscriptionRepository subscriptionRepository;
    private final TeamFeePaymentRepository paymentRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamService teamService;
    private final NotificationService notificationService;

    // ─────────────────────────────────────────────
    // 카드 등록(빌링키 발급) 준비 / 확정
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public TeamFeeDto.PrepareResponse prepareBillingAuth(String teamUid, String userUid) {
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (team.getMonthlyFee() == null || team.getMonthlyFee() <= 0) {
            throw new IllegalArgumentException("월 회비가 설정되지 않은 팀입니다.");
        }

        return TeamFeeDto.PrepareResponse.builder()
                .customerKey(userUid + "_" + teamUid)
                .teamUid(teamUid)
                .teamName(team.getName())
                .monthlyFee(team.getMonthlyFee())
                .build();
    }

    @Transactional
    public TeamFeeDto.ConfirmResponse confirmBillingAuth(TeamFeeDto.ConfirmRequest request, String userUid) {
        Team team = teamRepository.findByUid(request.getTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (team.getMonthlyFee() == null || team.getMonthlyFee() <= 0) {
            throw new IllegalArgumentException("월 회비가 설정되지 않은 팀입니다.");
        }

        Map<String, Object> issueBody = new HashMap<>();
        issueBody.put("authKey", request.getAuthKey());
        issueBody.put("customerKey", request.getCustomerKey());

        Map<?, ?> billingAuthResult;
        try {
            billingAuthResult = webClient.post()
                    .uri(TOSS_BILLING_ISSUE_URL)
                    .header("Authorization", "Basic " + encodedSecretKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(issueBody)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();
        } catch (WebClientResponseException e) {
            log.error("[TeamFee] 빌링키 발급 실패: {}", e.getResponseBodyAsString());
            throw new IllegalStateException("카드 등록에 실패했습니다: " + e.getResponseBodyAsString());
        }

        if (billingAuthResult == null || billingAuthResult.get("billingKey") == null) {
            throw new IllegalStateException("빌링키 발급 응답이 올바르지 않습니다.");
        }

        String billingKey = (String) billingAuthResult.get("billingKey");
        Object cardInfo = billingAuthResult.get("card");
        String cardCompany = null;
        String cardNumberMasked = null;
        if (cardInfo instanceof Map) {
            Map<?, ?> card = (Map<?, ?>) cardInfo;
            cardCompany = (String) card.get("issuerCode");
            cardNumberMasked = (String) card.get("number");
        }

        TeamFeeSubscription subscription = TeamFeeSubscription.builder()
                .teamUid(request.getTeamUid())
                .userUid(userUid)
                .customerKey(request.getCustomerKey())
                .billingKey(billingKey)
                .cardCompany(cardCompany)
                .cardNumberMasked(cardNumberMasked)
                .billingDay(LocalDate.now().getDayOfMonth())
                .status(TeamFeeSubscription.SubscriptionStatus.ACTIVE)
                .build();
        subscription = subscriptionRepository.save(subscription);

        // 첫 달 즉시 청구 — 실패 시 예외가 던져져 트랜잭션 전체가 롤백됨(가입 신청도 생성되지 않음)
        chargeSubscription(subscription, team);

        // 카드 등록 및 첫 결제 성공 후에만 실제 가입 신청 제출
        TeamMemberDto.JoinRequest joinRequest = TeamMemberDto.JoinRequest.builder()
                .teamUid(request.getTeamUid())
                .build();
        TeamMemberDto.Response joinResponse = teamService.joinTeam(joinRequest, userUid);

        return TeamFeeDto.ConfirmResponse.builder()
                .subscriptionUid(subscription.getUid())
                .teamMemberUid(joinResponse.getUid())
                .amount(team.getMonthlyFee())
                .build();
    }

    // ─────────────────────────────────────────────
    // 매일 정기 청구 배치 (매일 오전 3시 실행 — 정산 배치보다 뒤에 실행)
    // ─────────────────────────────────────────────

    @Scheduled(cron = "0 0 3 * * ?")
    @Transactional
    public void runDailyBilling() {
        int today = LocalDate.now().getDayOfMonth();
        String period = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));

        List<TeamFeeSubscription> activeSubscriptions =
                subscriptionRepository.findByStatus(TeamFeeSubscription.SubscriptionStatus.ACTIVE);

        for (TeamFeeSubscription subscription : activeSubscriptions) {
            if (subscription.getBillingDay() == null || subscription.getBillingDay() != today) continue;
            if (paymentRepository.findBySubscriptionUidAndPeriod(subscription.getUid(), period).isPresent()) continue;

            Team team = teamRepository.findByUid(subscription.getTeamUid()).orElse(null);
            if (team == null || team.getMonthlyFee() == null || team.getMonthlyFee() <= 0) continue;

            try {
                chargeSubscription(subscription, team);
                log.info("[TeamFee] 정기 청구 성공 — subscriptionUid={}, amount={}",
                        subscription.getUid(), team.getMonthlyFee());
            } catch (Exception e) {
                log.error("[TeamFee] 정기 청구 실패 — subscriptionUid={}, error={}",
                        subscription.getUid(), e.getMessage());
            }
        }
    }

    // ─────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────

    private void chargeSubscription(TeamFeeSubscription subscription, Team team) {
        String period = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String orderId = "teamfee-" + subscription.getUid() + "-" + period;

        Map<String, Object> body = new HashMap<>();
        body.put("customerKey", subscription.getCustomerKey());
        body.put("amount", team.getMonthlyFee());
        body.put("orderId", orderId);
        body.put("orderName", team.getName() + " 월 회비");

        TeamMember member = teamMemberRepository
                .findByTeamUidAndUserUid(subscription.getTeamUid(), subscription.getUserUid())
                .orElse(null);

        try {
            Map<?, ?> result = webClient.post()
                    .uri(String.format(TOSS_BILLING_CHARGE_URL, subscription.getBillingKey()))
                    .header("Authorization", "Basic " + encodedSecretKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            String paymentKey = result != null ? (String) result.get("paymentKey") : null;

            paymentRepository.save(TeamFeePayment.builder()
                    .subscriptionUid(subscription.getUid())
                    .teamUid(subscription.getTeamUid())
                    .userUid(subscription.getUserUid())
                    .amount(team.getMonthlyFee())
                    .period(period)
                    .status(TeamFeePayment.PaymentStatus.PAID)
                    .tossPaymentKey(paymentKey)
                    .paidDate(LocalDateTime.now())
                    .build());

            if (member != null && member.isFeeOverdue()) {
                member.setFeeOverdue(false);
                teamMemberRepository.save(member);
            }
        } catch (WebClientResponseException e) {
            log.error("[TeamFee] 청구 실패 — subscriptionUid={}, error={}",
                    subscription.getUid(), e.getResponseBodyAsString());

            paymentRepository.save(TeamFeePayment.builder()
                    .subscriptionUid(subscription.getUid())
                    .teamUid(subscription.getTeamUid())
                    .userUid(subscription.getUserUid())
                    .amount(team.getMonthlyFee())
                    .period(period)
                    .status(TeamFeePayment.PaymentStatus.FAILED)
                    .failReason(e.getResponseBodyAsString())
                    .build());

            if (member != null) {
                member.setFeeOverdue(true);
                teamMemberRepository.save(member);
                notificationService.createNotification(
                        member.getUserUid(),
                        Notification.NotificationType.SYSTEM,
                        "월 회비 결제에 실패했습니다",
                        team.getName() + " 팀 월 회비(" + String.format("%,d", team.getMonthlyFee())
                                + "원) 자동결제에 실패했습니다. 카드 정보를 확인해주세요. 미납 시 리그 경기 신청이 제한됩니다.",
                        subscription.getUid(),
                        "TEAM_FEE",
                        "/mypage"
                );
            }

            throw new IllegalStateException("정기결제 실패: " + e.getResponseBodyAsString());
        }
    }

    private String encodedSecretKey() {
        return Base64.getEncoder().encodeToString((tossSecretKey + ":").getBytes());
    }
}
