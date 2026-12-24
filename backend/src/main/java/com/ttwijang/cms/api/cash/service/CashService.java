package com.ttwijang.cms.api.cash.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

import javax.persistence.EntityManager;
import javax.persistence.LockModeType;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.ttwijang.cms.api.cash.dto.CashDto;
import com.ttwijang.cms.api.cash.repository.CashTransactionRepository;
import com.ttwijang.cms.api.cash.repository.CashWalletRepository;
import com.ttwijang.cms.api.cash.repository.TeamSponsorshipRepository;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.payment.service.PaymentGatewayClient;
import com.ttwijang.cms.api.sponsor.repository.SponsorSettingRepository;
import com.ttwijang.cms.api.sponsor.service.SponsorService;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.CashWallet;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.SponsorSetting;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamMember;
import com.ttwijang.cms.entity.TeamSponsorship;
import com.ttwijang.cms.entity.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CashService {

    private final CashWalletRepository walletRepository;
    private final CashTransactionRepository transactionRepository;
    private final TeamSponsorshipRepository sponsorshipRepository;
    private final TeamRepository teamRepository;
    private final SponsorSettingRepository sponsorSettingRepository;
    private final SponsorService sponsorService;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final PaymentGatewayClient paymentGatewayClient;
    private final PlatformTransactionManager transactionManager;
    private final EntityManager entityManager;

    private static final String DEFAULT_SETTING_UID = "default";
    private static final int REFUND_ELIGIBLE_DAYS = 7;
    /** 정산금 지급 기록의 referenceType — recordTeamFeePayment가 type.name()을 쓰므로 타입명과 같다 */
    public static final String SETTLEMENT_REFERENCE_TYPE = CashTransaction.TransactionType.SETTLEMENT.name();

    // 캐시 유효기간(개월) — PG 입점 조건이 "결제한 시점부터 1년 이내 소진, 1년 이상 사용 가능하면
    // 입점불가"라 충전 건별로 이 기간이 적용됨. 안내 페이지(serviceInfo.vue, refundPolicy.vue)에
    // 고지된 값과 반드시 일치해야 하므로, 바꿀 때 문구도 같이 고칠 것.
    @Value("${cash.validity-months:12}")
    private int cashValidityMonths;

    /** 충전/적립 건의 소멸일 — 지갑 단위가 아니라 건별로, 이후 사용해도 연장되지 않음 */
    private LocalDateTime lotExpireDate() {
        return LocalDateTime.now().plusMonths(cashValidityMonths);
    }

    /**
     * 지갑 행 잠금(없으면 생성). 잔액을 바꾸는 메서드는 전부 이걸로 지갑을 읽는다 — 동시 요청 직렬화.
     * 잠금 순서: 지갑 → lot. (CashWalletRepository.findByUserUidForUpdate 주석 참고)
     */
    private CashWallet lockOrCreateWallet(String userUid) {
        return walletRepository.findByUserUidForUpdate(userUid)
                .map(this::fresh)
                .orElseGet(() -> walletRepository.saveAndFlush(CashWallet.builder()
                        .userUid(userUid)
                        .balance(0)
                        .totalCharged(0)
                        .totalUsed(0)
                        .build()));
    }

    private CashWallet lockWallet(String userUid) {
        return walletRepository.findByUserUidForUpdate(userUid)
                .map(this::fresh)
                .orElseThrow(() -> new IllegalArgumentException("지갑이 존재하지 않습니다."));
    }

    /** 지갑 잠금 후 호출 — 사용 가능한 lot을 잠금 읽기로(최신 커밋 기준) 가져온다 */
    private List<CashTransaction> lockActiveLots(CashWallet wallet) {
        List<CashTransaction> lots = transactionRepository.findActiveLotsForUpdate(wallet.getUid(), LocalDateTime.now());
        lots.forEach(this::fresh);
        return lots;
    }

    /**
     * 잠금 쿼리로 가져온 엔티티를 DB 최신값으로 다시 읽는다(2026-12-01).
     * 같은 영속성 컨텍스트에 이미 올라와 있던 엔티티면 Hibernate는 FOR UPDATE 쿼리 결과로 상태를 덮지 않고 **예전에 읽은
     * 값을 그대로 돌려준다.** open-in-view(기본 켜짐)라 요청 하나가 컨텍스트를 공유하므로, 예를 들어 refundCharge의
     * 사전 검증에서 읽은 충전 건·지갑이 잠금 후에도 옛 잔여금액으로 남아 "그 사이 쓴 캐시"를 못 보고 카드 환불 + 잔여 덮어쓰기가
     * 될 수 있었다. 잠금 모드로 refresh해야 REPEATABLE READ 스냅샷이 아니라 최신 커밋을 읽는다.
     */
    private <T> T fresh(T entity) {
        entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
        return entity;
    }

    /**
     * 실제 사용 가능한 잔액 = 잠근 활성 lot 잔여 합계. 소멸일이 지났지만 아직 소멸 배치가 처리하지 않은 금액은
     * 제외되므로, 잔액 차감 전 검증은 wallet.getBalance()가 아니라 이 값으로 해야 함(배치는 하루 한 번만 돎).
     */
    private static int usableBalance(List<CashTransaction> lockedLots) {
        return lockedLots.stream().mapToInt(CashTransaction::getRemainingAmount).sum();
    }

    /**
     * 캐시 사용 시 소멸이 임박한 건부터 차감(FIFO). lockedLots는 {@link #lockActiveLots}로 읽은 목록(만료일 오름차순).
     * 호출 전에 {@link #usableBalance}로 잔액을 검증해야 함 — 여기서는 lot이 모자라면 경고만 남김.
     */
    private void consumeLots(CashWallet wallet, List<CashTransaction> lockedLots, int amount) {
        int remaining = amount;
        for (CashTransaction lot : lockedLots) {
            if (remaining <= 0) break;
            int take = Math.min(lot.getRemainingAmount(), remaining);
            lot.setRemainingAmount(lot.getRemainingAmount() - take);
            transactionRepository.save(lot);
            remaining -= take;
        }
        if (remaining > 0) {
            log.warn("[Cash] lot 잔액이 지갑 잔액보다 적습니다 — walletUid={}, 미차감액={}", wallet.getUid(), remaining);
        }
    }

    /**
     * 매치 취소 환급 등으로 캐시가 되돌아올 때, 소멸이 가장 임박한 기존 건에 되돌려 넣음.
     * 새 건으로 만들면 소멸일이 그만큼 뒤로 밀려 "결제일로부터 1년" 조건을 우회할 수 있으므로
     * 기존 건에 복원하고, 남은 건이 하나도 없을 때만 새 건을 만듦.
     */
    private void restoreToLot(CashWallet wallet, String userUid, int amount) {
        List<CashTransaction> lots = lockActiveLots(wallet);
        if (!lots.isEmpty()) {
            CashTransaction lot = lots.get(0);
            lot.setRemainingAmount(lot.getRemainingAmount() + amount);
            transactionRepository.save(lot);
            return;
        }
        transactionRepository.save(CashTransaction.builder()
                .walletUid(wallet.getUid())
                .userUid(userUid)
                .type(CashTransaction.TransactionType.EARN)
                .amount(amount)
                .balanceAfter(wallet.getBalance())
                .description("환급 캐시 (소멸 관리용)")
                .remainingAmount(amount)
                .expireDate(lotExpireDate())
                .status(CashTransaction.TransactionStatus.COMPLETED)
                .build());
    }

    /**
     * 지갑 조회 (없으면 생성)
     */
    @Transactional
    public CashDto.WalletResponse getOrCreateWallet(String userUid) {
        CashWallet wallet = walletRepository.findByUserUid(userUid)
                .orElseGet(() -> {
                    CashWallet newWallet = CashWallet.builder()
                            .userUid(userUid)
                            .balance(0)
                            .totalCharged(0)
                            .totalUsed(0)
                            .build();
                    return walletRepository.save(newWallet);
                });
        return toWalletResponse(wallet);
    }

    /**
     * 캐시 충전
     */
    @Transactional
    public CashDto.TransactionResponse charge(CashDto.ChargeRequest request, String userUid) {
        CashWallet wallet = lockOrCreateWallet(userUid);

        int newBalance = wallet.getBalance() + request.getAmount();
        wallet.setBalance(newBalance);
        wallet.setTotalCharged(wallet.getTotalCharged() + request.getAmount());
        wallet.setLastChargedDate(LocalDateTime.now());
        walletRepository.save(wallet);

        // 이 충전 건이 곧 소멸 관리 단위(lot) — 충전일 기준으로 소멸일이 정해지고 이후 연장되지 않음
        CashTransaction transaction = CashTransaction.builder()
                .walletUid(wallet.getUid())
                .userUid(userUid)
                .type(CashTransaction.TransactionType.CHARGE)
                .amount(request.getAmount())
                .balanceAfter(newBalance)
                .description("캐시 충전 (" + request.getPaymentMethod() + ")")
                .paymentUid(request.getPaymentReferenceId())
                .remainingAmount(request.getAmount())
                .expireDate(lotExpireDate())
                .build();
        transaction = transactionRepository.save(transaction);

        return toTransactionResponse(transaction);
    }

    /**
     * 팀 회비(가입비/월회비) 결제 기록 (캐시 사용내역용) — 카드로 직접 청구되는 결제라 지갑 잔액과는 무관함.
     * amount는 청구 금액(항상 양수) 표시용이고 balanceAfter는 현재 잔액 그대로 기록(변동 없음).
     */
    @Transactional
    public void recordTeamFeePayment(String userUid, int amount, CashTransaction.TransactionType type,
            String description, String referenceUid, String paymentUid, CashTransaction.TransactionStatus status) {
        CashWallet wallet = walletRepository.findByUserUid(userUid)
                .orElseGet(() -> {
                    CashWallet newWallet = CashWallet.builder()
                            .userUid(userUid)
                            .balance(0)
                            .totalCharged(0)
                            .totalUsed(0)
                            .build();
                    return walletRepository.save(newWallet);
                });

        CashTransaction transaction = CashTransaction.builder()
                .walletUid(wallet.getUid())
                .userUid(userUid)
                .type(type)
                .amount(amount)
                .balanceAfter(wallet.getBalance())
                .description(description)
                .paymentUid(paymentUid)
                .referenceUid(referenceUid)
                .referenceType(type.name())
                .status(status)
                .build();
        transactionRepository.save(transaction);
    }

    /**
     * 팀 정산금 지급 기록 (팀 운영자 캐시 사용내역용) — 정산금은 은행 계좌로 송금되므로 지갑 잔액과 무관한 기록.
     * 정산서 1건당 1행만 남긴다(이미 있으면 건너뜀). 정산이 COMPLETED로 바뀌는 트랜잭션 안에서 호출할 것 —
     * 완료 처리가 롤백되면 기록도 같이 롤백돼야 "지급 안 된 정산금이 내역에 찍히는" 일이 없다.
     */
    @Transactional
    public void recordSettlementPayout(String ownerUid, int amount, String description, String settlementUid, String paymentUid) {
        if (!transactionRepository.findByReferenceUidAndReferenceTypeAndType(
                settlementUid, SETTLEMENT_REFERENCE_TYPE, CashTransaction.TransactionType.SETTLEMENT).isEmpty()) {
            return;
        }
        recordTeamFeePayment(ownerUid, amount, CashTransaction.TransactionType.SETTLEMENT, description,
                settlementUid, paymentUid, CashTransaction.TransactionStatus.COMPLETED);
    }

    /**
     * 캐시 충전 환불 — 충전일로부터 7일 이내, 그 충전 건에 남은 금액(lot 잔여) 범위 안에서만 원 결제수단(이니시스)으로 환불.
     * ⚠️ 지갑 잔액만 보면 안 된다(2026-11 수정): 충전 A·B 후 A를 써도 잔액은 B만큼 남아 A가 환불됐고, B lot은 그대로라
     * 다시 쓸 수 있었다 → 카드로 돌려준 돈이 팀 정산금으로도 나가 회사 적자. 환불 금액만큼 그 lot에서 정확히 차감한다.
     */
    /*
     * ⚠️ 트랜잭션을 건별로 나눈다(2026-11-30). 예전엔 전체가 한 트랜잭션이라, A건 PG 취소 성공 → B건 PG 취소 실패 시
     * 예외로 DB가 전부 롤백돼 A는 카드로 환불됐는데 캐시는 그대로 남았다(이중 지급).
     * 이제 건마다 [지갑 잠금 → 재검증 → PG 취소 → DB 반영]을 각자 커밋하므로, 중간에 실패해도 앞 건은 정확히 반영된다.
     * 이 메서드에 @Transactional을 다시 붙이지 말 것 — 붙이면 건별 커밋이 바깥 트랜잭션에 묶여 같은 문제가 재발한다.
     */
    public List<CashDto.TransactionResponse> refundCharge(List<String> transactionUids, String userUid) {
        if (new HashSet<>(transactionUids).size() != transactionUids.size()) {
            throw new IllegalArgumentException("같은 충전 내역이 중복 선택되었습니다.");
        }

        // 1) 사전 검증 — 하나라도 조건을 못 맞추면 아무것도 환불하지 않는다(기존 동작 유지)
        LocalDateTime cutoff = LocalDateTime.now().minusDays(REFUND_ELIGIBLE_DAYS);
        List<CashTransaction> targets = transactionRepository.findAllById(transactionUids);
        if (targets.size() != transactionUids.size()) {
            throw new IllegalArgumentException("존재하지 않는 거래 내역이 포함되어 있습니다.");
        }
        int totalRefundAmount = 0;
        for (CashTransaction t : targets) {
            validateRefundable(t, userUid, cutoff);
            totalRefundAmount += t.getAmount();
        }
        CashWallet wallet = walletRepository.findByUserUid(userUid)
                .orElseThrow(() -> new IllegalArgumentException("지갑이 존재하지 않습니다."));
        if (wallet.getBalance() < totalRefundAmount) {
            throw new IllegalArgumentException("이미 사용된 캐시가 있어 선택한 금액을 환불할 수 없습니다.");
        }

        // 2) 건별 처리 — 각자 새 트랜잭션에서 잠금 후 재검증(사전 검증과 PG 호출 사이에 캐시를 썼을 수 있으므로)
        List<CashDto.TransactionResponse> responses = new ArrayList<>();
        for (String uid : transactionUids) {
            try {
                responses.add(newTransaction().execute(status -> refundOneCharge(uid, userUid)));
            } catch (RuntimeException e) {
                if (responses.isEmpty()) throw e;
                // 앞 건은 이미 카드 환불·캐시 차감이 커밋됐다 — 실패를 숨기지 않고 몇 건 됐는지 알려준다
                throw new IllegalArgumentException(responses.size() + "건은 환불되었으나 나머지는 실패했습니다: " + e.getMessage());
            }
        }
        return responses;
    }

    /** 충전 1건 환불 — refundCharge가 건마다 새 트랜잭션으로 호출. 잠금 순서: 지갑 → 충전 건. */
    private CashDto.TransactionResponse refundOneCharge(String transactionUid, String userUid) {
        CashWallet wallet = lockWallet(userUid);
        CashTransaction t = transactionRepository.findByUidForUpdate(transactionUid)
                .map(this::fresh)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 거래 내역이 포함되어 있습니다."));
        validateRefundable(t, userUid, LocalDateTime.now().minusDays(REFUND_ELIGIBLE_DAYS));
        if (wallet.getBalance() < t.getAmount()) {
            throw new IllegalArgumentException("이미 사용된 캐시가 있어 선택한 금액을 환불할 수 없습니다.");
        }

        try {
            paymentGatewayClient.cancelPayment(t.getPaymentUid(), "고객 요청에 의한 캐시 충전 환불");
        } catch (Exception e) {
            log.warn("[Cash] 충전 환불 PG 취소 실패 — transactionUid={}, error={}", transactionUid, e.getMessage());
            throw new IllegalArgumentException("환불 처리 중 결제 취소에 실패했습니다. 잠시 후 다시 시도해주세요.");
        }

        // ── 여기부터는 카드 환불 완료 상태 — DB 반영이 실패하면 카드 환불 + 캐시 잔존이 되므로 크게 남긴다 ──
        try {
            t.setStatus(CashTransaction.TransactionStatus.CANCELLED);
            // 환불액만큼만 이 lot에서 뺀다 — 다른 lot에서 복원된 환급분(잔여 − 충전액)은 그대로 사용 가능
            t.setRemainingAmount(t.getRemainingAmount() - t.getAmount());
            transactionRepository.save(t);

            int newBalance = wallet.getBalance() - t.getAmount();
            wallet.setBalance(newBalance);
            wallet.setTotalRefunded((wallet.getTotalRefunded() != null ? wallet.getTotalRefunded() : 0) + t.getAmount());
            walletRepository.save(wallet);

            CashTransaction refundTransaction = transactionRepository.saveAndFlush(CashTransaction.builder()
                    .walletUid(wallet.getUid())
                    .userUid(userUid)
                    .type(CashTransaction.TransactionType.REFUND)
                    .amount(t.getAmount())
                    .balanceAfter(newBalance)
                    .description("캐시 충전 환불 (원 결제수단으로 환불)")
                    .paymentUid(t.getPaymentUid())
                    .referenceUid(t.getUid())
                    .referenceType("CHARGE_REFUND")
                    .status(CashTransaction.TransactionStatus.COMPLETED)
                    .build());
            return toTransactionResponse(refundTransaction);
        } catch (RuntimeException e) {
            log.error("[Cash] ⚠️ PG 환불은 완료됐는데 DB 반영 실패 — 수동 조치 필요(캐시 회수). userUid={}, transactionUid={}, tid={}, amount={}",
                    userUid, transactionUid, t.getPaymentUid(), t.getAmount(), e);
            throw e;
        }
    }

    /** 충전 환불 가능 조건(소유자 포함) — 사전 검증과 잠금 후 재검증이 같이 쓴다. isRefundableCharge와 같은 규칙. */
    private void validateRefundable(CashTransaction t, String userUid, LocalDateTime cutoff) {
        if (!t.getUserUid().equals(userUid)) {
            throw new IllegalArgumentException("본인의 거래 내역만 환불할 수 있습니다.");
        }
        if (t.getType() != CashTransaction.TransactionType.CHARGE) {
            throw new IllegalArgumentException("충전 내역만 환불할 수 있습니다.");
        }
        if (t.getStatus() == CashTransaction.TransactionStatus.CANCELLED) {
            throw new IllegalArgumentException("이미 환불된 충전 내역이 포함되어 있습니다.");
        }
        if (t.getCreatedDate().isBefore(cutoff)) {
            throw new IllegalArgumentException("충전일로부터 7일이 지나 환불할 수 없는 내역이 포함되어 있습니다.");
        }
        if (t.getPaymentUid() == null || t.getPaymentUid().isBlank()) {
            throw new IllegalArgumentException("결제 정보가 없어 환불할 수 없는 내역이 포함되어 있습니다.");
        }
        // 그 충전 건에 충전액 이상이 남아 있어야 함 — 매치 취소 환급이 다른 lot으로 복원(restoreToLot)되면
        // 잔여가 충전액보다 클 수도 있다. 이니시스 결제취소는 전액 취소만 쓰므로 일부 사용한 건은 환불 불가.
        if (t.getRemainingAmount() == null || t.getRemainingAmount() < t.getAmount()) {
            throw new IllegalArgumentException("이미 사용한 충전 내역은 환불할 수 없습니다.");
        }
    }

    private TransactionTemplate newTransaction() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return tx;
    }

    /**
     * 캐시 사용
     */
    @Transactional
    public CashDto.TransactionResponse use(CashDto.UseRequest request, String userUid) {
        CashWallet wallet = lockWallet(userUid);
        List<CashTransaction> lots = lockActiveLots(wallet);

        // wallet.getBalance()가 아니라 사용 가능 잔액으로 검증 — 소멸일이 지났지만 아직 소멸 배치가
        // 처리하지 않은 금액을 쓰지 못하게 해야 함(배치는 하루 한 번만 돎)
        if (usableBalance(lots) < request.getAmount()) {
            throw new IllegalArgumentException("잔액이 부족합니다.");
        }

        consumeLots(wallet, lots, request.getAmount());

        int newBalance = wallet.getBalance() - request.getAmount();
        wallet.setBalance(newBalance);
        wallet.setTotalUsed(wallet.getTotalUsed() + request.getAmount());
        walletRepository.save(wallet);

        CashTransaction transaction = CashTransaction.builder()
                .walletUid(wallet.getUid())
                .userUid(userUid)
                .type(CashTransaction.TransactionType.USE)
                .amount(request.getAmount())
                .balanceAfter(newBalance)
                .description(request.getDescription())
                .referenceUid(request.getReferenceUid())
                .referenceType(request.getReferenceType())
                .build();
        transaction = transactionRepository.save(transaction);

        return toTransactionResponse(transaction);
    }

    /**
     * 캐시 적립 (포인트 획득 등)
     */
    @Transactional
    public CashDto.TransactionResponse earn(int amount, String description, String userUid) {
        CashWallet wallet = lockOrCreateWallet(userUid);

        int newBalance = wallet.getBalance() + amount;
        wallet.setBalance(newBalance);
        walletRepository.save(wallet);

        // 적립 건도 충전과 동일하게 자기 소멸일을 갖는 lot
        CashTransaction transaction = CashTransaction.builder()
                .walletUid(wallet.getUid())
                .userUid(userUid)
                .type(CashTransaction.TransactionType.EARN)
                .amount(amount)
                .balanceAfter(newBalance)
                .description(description)
                .remainingAmount(amount)
                .expireDate(lotExpireDate())
                .build();
        transaction = transactionRepository.save(transaction);

        return toTransactionResponse(transaction);
    }

    /**
     * 캐시 환불
     */
    @Transactional
    public void refund(String userUid, int amount, String description, String referenceUid, String referenceType) {
        CashWallet wallet = lockOrCreateWallet(userUid);

        int newBalance = wallet.getBalance() + amount;
        wallet.setBalance(newBalance);
        walletRepository.save(wallet);

        // 되돌아온 캐시는 새 lot을 만들지 않고 기존 건에 복원 — 소멸일이 뒤로 밀리는 걸 막기 위함
        restoreToLot(wallet, userUid, amount);

        CashTransaction transaction = CashTransaction.builder()
                .walletUid(wallet.getUid())
                .userUid(userUid)
                .type(CashTransaction.TransactionType.REFUND)
                .amount(amount)
                .balanceAfter(newBalance)
                .description(description)
                .referenceUid(referenceUid)
                .referenceType(referenceType)
                .build();
        transactionRepository.save(transaction);
    }

    /**
     * 회원 탈퇴 시 잔여 캐시 소멸(환불 없음, 탈퇴 화면에서 사용자 동의를 받음).
     * 소멸 배치와 같은 EXPIRE 타입으로 남겨 관리자 "캐시 소멸 내역"에서 함께 조회되게 하고,
     * referenceType=WITHDRAW로 유효기간 만료 소멸과 구분함.
     *
     * @return 소멸된 금액 (잔액이 없으면 0, 거래 기록도 남기지 않음)
     */
    @Transactional
    public int forfeitOnWithdraw(String userUid) {
        CashWallet wallet = walletRepository.findByUserUidForUpdate(userUid).map(this::fresh).orElse(null);
        if (wallet == null) return 0;

        for (CashTransaction lot : transactionRepository.findByWalletUidAndRemainingAmountGreaterThan(wallet.getUid(), 0)) {
            fresh(lot);
            lot.setRemainingAmount(0);
            transactionRepository.save(lot);
        }

        int forfeited = wallet.getBalance();
        if (forfeited <= 0) return 0;

        wallet.setBalance(0);
        walletRepository.save(wallet);

        transactionRepository.save(CashTransaction.builder()
                .walletUid(wallet.getUid())
                .userUid(userUid)
                .type(CashTransaction.TransactionType.EXPIRE)
                .amount(forfeited)
                .balanceAfter(0)
                .description("회원 탈퇴로 소멸")
                .referenceUid(userUid)
                .referenceType("WITHDRAW")
                .status(CashTransaction.TransactionStatus.COMPLETED)
                .build());
        return forfeited;
    }

    /**
     * 거래 내역 조회
     */
    @Transactional(readOnly = true)
    public Page<CashDto.TransactionResponse> getTransactions(String userUid, Pageable pageable) {
        CashWallet wallet = walletRepository.findByUserUid(userUid)
                .orElseThrow(() -> new IllegalArgumentException("지갑이 존재하지 않습니다."));
        return transactionRepository.findByWalletUid(wallet.getUid(), pageable)
                .map(this::toTransactionResponse);
    }

    /**
     * 기간별 거래 내역 조회
     */
    @Transactional(readOnly = true)
    public Page<CashDto.TransactionResponse> getTransactionsByDateRange(
            String userUid, LocalDateTime startDate, LocalDateTime endDate, Pageable pageable) {
        CashWallet wallet = walletRepository.findByUserUid(userUid)
                .orElseThrow(() -> new IllegalArgumentException("지갑이 존재하지 않습니다."));
        return transactionRepository.findByWalletUidAndDateRange(wallet.getUid(), startDate, endDate, pageable)
                .map(this::toTransactionResponse);
    }

    /**
     * 팀 후원하기
     * - 후원 금액이 관리자 설정 구단주 기준금액 이상이고 아직 구단주가 없으면 자동으로 구단주 등록
     */
    @Transactional
    public CashDto.SponsorshipResponse sponsorTeam(CashDto.SponsorshipRequest request, String sponsorUid) {
        // 팀 행 잠금 후 최신 상태로(2026-12-04) — 동시 광고 결제가 둘 다 "구단주 없음"을 보고 구단주가 둘 기록되거나
        // 팀 누적 광고금(totalSponsorship)이 한 건 덮어써지던 것 방지. 잠금 순서: 팀 → 지갑.
        Team team = fresh(teamRepository.findByUid(request.getTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다.")));
        if (team.getStatus() != Team.TeamStatus.ACTIVE) {
            throw new IllegalArgumentException("광고할 수 없는 팀입니다.");
        }

        if (request.getAmount() == null || request.getAmount() < 1) {
            throw new IllegalArgumentException("광고 금액을 입력해주세요.");
        }

        // 구단주 기준 금액 조회
        SponsorSetting setting = sponsorSettingRepository.findByUid(DEFAULT_SETTING_UID).orElse(null);
        int ownerThreshold = (setting != null && setting.getOwnerAmount() != null) ? setting.getOwnerAmount() : 0;

        // 기존 누적 후원금 합산
        int previousTotal = sponsorshipRepository
                .findByTeamUidAndSponsorUidAndStatus(request.getTeamUid(), sponsorUid, TeamSponsorship.SponsorshipStatus.ACTIVE)
                .stream()
                .mapToInt(s -> s.getAmount() != null ? s.getAmount() : 0)
                .sum();

        // 구단주 자동 판정: 누적 총액이 기준금액 이상 AND 아직 구단주 없음
        boolean becomeOwner = ownerThreshold > 0
                && (previousTotal + request.getAmount()) >= ownerThreshold
                && team.getSponsorOwnerUid() == null;

        TeamSponsorship.SponsorshipType actualType = becomeOwner
                ? TeamSponsorship.SponsorshipType.OWNER
                : TeamSponsorship.SponsorshipType.ONE_TIME;

        // 캐시 차감 (모든 후원 유형)
        CashDto.UseRequest useRequest = CashDto.UseRequest.builder()
                .amount(request.getAmount())
                .description(team.getName() + " 팀 광고")
                .referenceUid(request.getTeamUid())
                .referenceType("SPONSORSHIP")
                .build();
        use(useRequest, sponsorUid);

        TeamSponsorship sponsorship = TeamSponsorship.builder()
                .teamUid(request.getTeamUid())
                .sponsorUid(sponsorUid)
                .sponsorUserUid(sponsorUid)
                .type(actualType)
                .amount(request.getAmount())
                .totalAmount(request.getAmount())
                .message(request.getMessage())
                .status(TeamSponsorship.SponsorshipStatus.ACTIVE)
                .build();
        sponsorship = sponsorshipRepository.save(sponsorship);

        // 광고 배너 이미지가 첨부된 경우 팀 배너에 추가
        if (request.getBannerImageUrl() != null && !request.getBannerImageUrl().isBlank()) {
            sponsorService.appendSponsorBannerImage(
                    team.getUid(), team.getName(), request.getBannerImageUrl(), request.getMessage());
        }

        // 구단주로 등록
        if (becomeOwner) {
            team.setSponsorOwnerUid(sponsorUid);
        }

        // 팀 총 후원금 업데이트
        int currentTotal = team.getTotalSponsorship() != null ? team.getTotalSponsorship() : 0;
        team.setTotalSponsorship(currentTotal + request.getAmount());
        teamRepository.save(team);

        return toSponsorshipResponse(sponsorship, team);
    }

    /**
     * 팀 후원 목록 조회
     */
    @Transactional(readOnly = true)
    public List<CashDto.SponsorshipResponse> getTeamSponsorships(String teamUid) {
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        return sponsorshipRepository.findByTeamUidOrderByCreatedDateDesc(teamUid).stream()
                .map(s -> toSponsorshipResponse(s, team))
                .collect(Collectors.toList());
    }

    /**
     * 내 후원 목록 조회
     */
    @Transactional(readOnly = true)
    public List<CashDto.SponsorshipResponse> getMySponsorships(String sponsorUid) {
        return sponsorshipRepository.findBySponsorUid(sponsorUid).stream()
                .map(s -> {
                    Team team = teamRepository.findByUid(s.getTeamUid()).orElse(null);
                    return toSponsorshipResponse(s, team);
                })
                .collect(Collectors.toList());
    }

    /**
     * 팀 후원 요약 조회
     */
    @Transactional(readOnly = true)
    public CashDto.TeamSponsorshipSummary getTeamSponsorshipSummary(String teamUid) {
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        List<TeamSponsorship> sponsorships = sponsorshipRepository.findByTeamUidAndStatus(teamUid, TeamSponsorship.SponsorshipStatus.ACTIVE);

        int ownerCount = (int) sponsorships.stream()
                .filter(s -> s.getType() == TeamSponsorship.SponsorshipType.OWNER)
                .count();
        int regularCount = (int) sponsorships.stream()
                .filter(s -> s.getType() == TeamSponsorship.SponsorshipType.REGULAR)
                .count();
        int oneTimeCount = (int) sponsorships.stream()
                .filter(s -> s.getType() == TeamSponsorship.SponsorshipType.ONE_TIME)
                .count();
        long totalAmount = sponsorships.stream()
                .mapToLong(s -> s.getTotalAmount() != null ? s.getTotalAmount() : 0)
                .sum();

        return CashDto.TeamSponsorshipSummary.builder()
                .teamUid(teamUid)
                .teamName(team.getName())
                .ownerCount(ownerCount)
                .regularSponsorCount(regularCount)
                .oneTimeSponsorCount(oneTimeCount)
                .totalSponsorshipAmount(totalAmount)
                .build();
    }

    /**
     * 관리자 포인트 지급/차감
     */
    @Transactional
    public CashDto.TransactionResponse adminAdjust(CashDto.AdminAdjustRequest request) {
        CashWallet wallet = lockOrCreateWallet(request.getUserUid());

        String desc = request.getDescription() != null ? request.getDescription() : "";
        int newBalance;
        CashTransaction.TransactionType type;

        if (request.getType() == CashTransaction.TransactionType.EARN) {
            newBalance = wallet.getBalance() + request.getAmount();
            wallet.setBalance(newBalance);
            type = CashTransaction.TransactionType.EARN;
            notificationService.createNotification(
                    request.getUserUid(), Notification.NotificationType.SYSTEM,
                    "포인트 지급",
                    request.getAmount() + "원이 지급되었습니다." + (desc.isEmpty() ? "" : " (" + desc + ")"),
                    null, "ADMIN", "/cash-history");
        } else if (request.getType() == CashTransaction.TransactionType.USE) {
            List<CashTransaction> lots = lockActiveLots(wallet);
            int usable = usableBalance(lots);
            if (usable < request.getAmount()) {
                throw new IllegalArgumentException("잔액 부족. 현재 잔액: " + usable + "원");
            }
            consumeLots(wallet, lots, request.getAmount());
            newBalance = wallet.getBalance() - request.getAmount();
            wallet.setBalance(newBalance);
            wallet.setTotalUsed(wallet.getTotalUsed() + request.getAmount());
            type = CashTransaction.TransactionType.USE;
            notificationService.createNotification(
                    request.getUserUid(), Notification.NotificationType.SYSTEM,
                    "포인트 차감",
                    request.getAmount() + "원이 차감되었습니다." + (desc.isEmpty() ? "" : " (" + desc + ")"),
                    null, "ADMIN", "/cash-history");
        } else {
            throw new IllegalArgumentException("지급(EARN) 또는 차감(USE)만 가능합니다.");
        }

        walletRepository.save(wallet);

        boolean isEarn = type == CashTransaction.TransactionType.EARN;
        String defaultDesc = isEarn ? "관리자 포인트 지급" : "관리자 포인트 차감";
        CashTransaction transaction = CashTransaction.builder()
                .walletUid(wallet.getUid())
                .userUid(request.getUserUid())
                .type(type)
                .amount(request.getAmount())
                .balanceAfter(newBalance)
                .description(desc.isEmpty() ? defaultDesc : desc)
                .referenceType("ADMIN")
                .status(CashTransaction.TransactionStatus.COMPLETED)
                // 지급(EARN)은 소멸 대상 lot이 되고, 차감(USE)은 위에서 이미 lot을 소진시킴
                .remainingAmount(isEarn ? request.getAmount() : null)
                .expireDate(isEarn ? lotExpireDate() : null)
                .build();
        return toTransactionResponse(transactionRepository.save(transaction));
    }

    /**
     * 관리자용 유저별 거래 내역 조회
     */
    @Transactional(readOnly = true)
    public Page<CashDto.TransactionResponse> getTransactionsByUserUid(String userUid, Pageable pageable) {
        return getTransactionsByUserUid(userUid, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<CashDto.TransactionResponse> getTransactionsByUserUid(String userUid,
            CashTransaction.TransactionType type, Pageable pageable) {
        Page<CashTransaction> page = type == null
                ? transactionRepository.findByUserUid(userUid, pageable)
                : transactionRepository.findByUserUidAndType(userUid, type, pageable);
        return page.map(this::toTransactionResponse);
    }

    private CashDto.WalletResponse toWalletResponse(CashWallet wallet) {
        return CashDto.WalletResponse.builder()
                .uid(wallet.getUid())
                .userUid(wallet.getUserUid())
                .balance(wallet.getBalance())
                .totalCharged(wallet.getTotalCharged())
                .totalUsed(wallet.getTotalUsed())
                .lastChargedDate(wallet.getLastChargedDate())
                .build();
    }

    /** refundCharge의 건별 조건과 같음(소유자 검증 제외) — 둘을 같이 고칠 것 */
    private boolean isRefundableCharge(CashTransaction t, LocalDateTime cutoff) {
        return t.getType() == CashTransaction.TransactionType.CHARGE
                && t.getStatus() != CashTransaction.TransactionStatus.CANCELLED
                && !t.getCreatedDate().isBefore(cutoff)
                && t.getPaymentUid() != null && !t.getPaymentUid().isBlank()
                && t.getRemainingAmount() != null && t.getRemainingAmount() >= t.getAmount();
    }

    private CashDto.TransactionResponse toTransactionResponse(CashTransaction transaction) {
        return CashDto.TransactionResponse.builder()
                .uid(transaction.getUid())
                .walletUid(transaction.getWalletUid())
                .userUid(transaction.getUserUid())
                .transactionType(transaction.getType())
                .referenceType(transaction.getReferenceType())
                .status(transaction.getStatus())
                .refundable(isRefundableCharge(transaction, LocalDateTime.now().minusDays(REFUND_ELIGIBLE_DAYS)))
                .amount(transaction.getAmount())
                .balanceAfter(transaction.getBalanceAfter())
                .description(transaction.getDescription())
                .createdDate(transaction.getCreatedDate())
                .build();
    }

    private CashDto.SponsorshipResponse toSponsorshipResponse(TeamSponsorship sponsorship, Team team) {
        User sponsor = userRepository.findByUid(sponsorship.getSponsorUserUid()).orElse(null);
        TeamMember member = teamMemberRepository
                .findByTeamUidAndUserUid(sponsorship.getTeamUid(), sponsorship.getSponsorUserUid())
                .orElse(null);
        return CashDto.SponsorshipResponse.builder()
                .uid(sponsorship.getUid())
                .teamUid(sponsorship.getTeamUid())
                .teamName(team != null ? team.getName() : "")
                .sponsorUid(sponsorship.getSponsorUid())
                .sponsorName(sponsor != null ? sponsor.getActualName() : null)
                .sponsorProfileUrl(sponsor != null ? sponsor.getProfileImageUrl() : null)
                .sponsorMemberUid(member != null ? member.getUid() : null)
                .sponsorshipType(sponsorship.getType())
                .amount(sponsorship.getAmount())
                .totalAmount(sponsorship.getTotalAmount())
                .status(sponsorship.getStatus())
                .message(sponsorship.getMessage())
                .createdDate(sponsorship.getCreatedDate())
                .build();
    }
}
