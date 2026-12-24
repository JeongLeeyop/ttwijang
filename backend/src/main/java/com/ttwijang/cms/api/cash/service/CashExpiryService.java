package com.ttwijang.cms.api.cash.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.ttwijang.cms.api.cash.dto.CashDto;
import com.ttwijang.cms.api.cash.repository.CashTransactionRepository;
import com.ttwijang.cms.api.cash.repository.CashWalletRepository;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.CashWallet;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 캐시 유효기간 만료 처리 배치.
 *
 * PG 입점 조건이 "포인트충전 소진기한은 결제한 시점부터 1년 이내, 1년 이상 사용 가능하면 입점불가"라,
 * 소멸일은 **충전 건별로 그 충전일 기준**으로 정해지고 이후 사용해도 연장되지 않음.
 * (지갑 단위로 최종 활동일마다 갱신하면 계속 이용하는 사용자가 무기한 보유하게 되어 조건 위반)
 *
 * 만료 시 환불은 하지 않고 소멸시키되, 사전 고지 없이 소멸시키면 분쟁 소지가 있어
 * 소멸 예정일 전에 알림을 한 번 발송함.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CashExpiryService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy년 M월 d일");

    private final CashWalletRepository walletRepository;
    private final CashTransactionRepository transactionRepository;
    private final NotificationService notificationService;
    private final PlatformTransactionManager transactionManager;

    /** 소멸 며칠 전에 사전 알림을 보낼지 — 안내 페이지 고지 문구와 일치시켜야 함 */
    @Value("${cash.expire-notice-days:30}")
    private int expireNoticeDays;

    /**
     * 매일 오전 4시 실행 — 정산(2시)/팀 회비 청구(3시) 배치보다 뒤에 돌려서,
     * 그날 정산·청구로 잔액이 변동된 지갑이 소멸 대상으로 잡히지 않도록 함.
     *
     * 건별 트랜잭션(2026-12-01) — 예전엔 배치 전체가 한 트랜잭션이라 (1) 처리한 지갑 잠금을 배치가 끝날 때까지 쥐고 있어
     * 그 사용자의 결제·사용이 대기했고, (2) 한 건에서 난 예외가 catch돼도 트랜잭션이 rollback-only가 되어 전체가 롤백됐다.
     */
    @Scheduled(cron = "0 0 4 * * ?")
    public void runDailyExpiry() {
        sendExpiryNotices();
        expireLots();
    }

    /** 소멸 예정 사전 알림 */
    private void sendExpiryNotices() {
        LocalDateTime now = LocalDateTime.now();
        List<CashTransaction> lots =
                transactionRepository.findLotsToNotifyExpiry(now.plusDays(expireNoticeDays), now);

        for (CashTransaction lot : lots) {
            try {
                inNewTransaction(() -> sendExpiryNotice(lot));
            } catch (Exception e) {
                // 한 건 실패가 나머지 대상 처리를 막지 않도록 개별 처리
                log.error("[CashExpiry] 소멸 예정 알림 실패 — transactionUid={}, error={}",
                        lot.getUid(), e.getMessage());
            }
        }
        if (!lots.isEmpty()) {
            log.info("[CashExpiry] 소멸 예정 알림 발송 — {}건", lots.size());
        }
    }

    /**
     * 알림 1건 — 자체 트랜잭션. lot은 트랜잭션 밖에서 읽은 것이라 save로 쓰면 그 사이 사용된 remainingAmount를
     * 옛 값으로 되돌린다 → 플래그만 UPDATE한다.
     */
    private void sendExpiryNotice(CashTransaction lot) {
        notificationService.createNotification(
                lot.getUserUid(),
                Notification.NotificationType.SYSTEM,
                "캐시 소멸 예정 안내",
                String.format("%s에 캐시 %,d원이 소멸될 예정입니다. 소멸 전에 사용해주세요.",
                        lot.getExpireDate().format(DATE_FORMAT), lot.getRemainingAmount()),
                lot.getUid(),
                "CASH",
                "/cash-history");
        transactionRepository.markExpireNoticeSent(lot.getUid());
    }

    /** 유효기간이 지난 충전/적립 건 소멸 처리 */
    private void expireLots() {
        LocalDateTime now = LocalDateTime.now();
        List<CashTransaction> lots = transactionRepository.findLotsToExpire(now);

        for (CashTransaction candidate : lots) {
            try {
                inNewTransaction(() -> expireLot(candidate.getUid(), candidate.getWalletUid(), now));
            } catch (Exception e) {
                log.error("[CashExpiry] 소멸 처리 실패 — transactionUid={}, error={}",
                        candidate.getUid(), e.getMessage());
            }
        }
    }

    /** lot 1건 소멸 — 자체 트랜잭션. 잠금 순서는 사용·환불과 같은 지갑 → lot. */
    private void expireLot(String lotUid, String walletUid, LocalDateTime now) {
        CashWallet wallet = walletRepository.findByUidForUpdate(walletUid).orElse(null);
        if (wallet == null) {
            log.error("[CashExpiry] 지갑을 찾을 수 없음 — walletUid={}", walletUid);
            return;
        }
        // 목록 조회 이후 사용·환불로 잔여가 바뀌었을 수 있어 잠근 뒤 다시 읽는다
        CashTransaction lot = transactionRepository.findByUidForUpdate(lotUid).orElse(null);
        if (lot == null || lot.getRemainingAmount() == null || lot.getRemainingAmount() <= 0
                || lot.getExpireDate() == null || lot.getExpireDate().isAfter(now)) {
            return;
        }
        int expiredAmount = lot.getRemainingAmount();

        lot.setRemainingAmount(0);
        transactionRepository.save(lot);

        // 잔액이 음수가 되지 않도록 방어 — 정상 상태라면 lot 합계와 지갑 잔액이 일치함
        int newBalance = Math.max(0, wallet.getBalance() - expiredAmount);
        wallet.setBalance(newBalance);
        walletRepository.save(wallet);

        transactionRepository.save(CashTransaction.builder()
                .walletUid(wallet.getUid())
                .userUid(lot.getUserUid())
                .type(CashTransaction.TransactionType.EXPIRE)
                .amount(expiredAmount)
                .balanceAfter(newBalance)
                .description("유효기간 만료로 소멸")
                .referenceUid(lot.getUid())
                .referenceType("EXPIRE")
                .status(CashTransaction.TransactionStatus.COMPLETED)
                .build());

        notificationService.createNotification(
                lot.getUserUid(),
                Notification.NotificationType.SYSTEM,
                "캐시 소멸 안내",
                String.format("유효기간이 만료되어 캐시 %,d원이 소멸되었습니다.", expiredAmount),
                wallet.getUid(),
                "CASH",
                "/cash-history");

        log.info("[CashExpiry] 소멸 처리 — transactionUid={}, amount={}", lot.getUid(), expiredAmount);
    }

    private void inNewTransaction(Runnable work) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.executeWithoutResult(status -> work.run());
    }

    /**
     * 관리자용 소멸 내역 — 배치가 남긴 EXPIRE 거래를 원 충전/적립 건(referenceUid)과 함께 보여줌.
     * 소멸은 잔액만 0으로 만들고 원 건은 지우지 않으므로 언제든 역추적 가능.
     */
    @Transactional(readOnly = true)
    public Page<CashDto.ExpiredLogResponse> getExpiredLogs(LocalDateTime startDate, LocalDateTime endDate,
            Pageable pageable) {
        Page<CashTransaction> page = transactionRepository.findByTypeAndCreatedDateBetween(
                CashTransaction.TransactionType.EXPIRE, startDate, endDate, pageable);

        List<String> lotUids = page.getContent().stream()
                .map(CashTransaction::getReferenceUid)
                .collect(Collectors.toList());
        Map<String, CashTransaction> lots = transactionRepository.findAllById(lotUids).stream()
                .collect(Collectors.toMap(CashTransaction::getUid, Function.identity()));

        return page.map(tx -> {
            CashTransaction lot = lots.get(tx.getReferenceUid());
            User user = tx.getUser();
            return CashDto.ExpiredLogResponse.builder()
                    .uid(tx.getUid())
                    .userUid(tx.getUserUid())
                    .userId(user != null ? user.getUserId() : null)
                    .userName(user != null ? user.getActualName() : null)
                    .reason(tx.getReferenceType())
                    .amount(tx.getAmount())
                    .balanceAfter(tx.getBalanceAfter())
                    .lotUid(tx.getReferenceUid())
                    .lotType(lot != null ? lot.getType() : null)
                    .lotCreatedDate(lot != null ? lot.getCreatedDate() : null)
                    .expireDate(lot != null ? lot.getExpireDate() : null)
                    .createdDate(tx.getCreatedDate())
                    .build();
        });
    }
}
