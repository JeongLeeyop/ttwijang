package com.ttwijang.cms.api.cash.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.cash.repository.CashTransactionRepository;
import com.ttwijang.cms.api.cash.repository.CashWalletRepository;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.entity.CashTransaction;
import com.ttwijang.cms.entity.CashWallet;
import com.ttwijang.cms.entity.Notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 캐시 유효기간 만료 처리 배치.
 *
 * 캐시를 무기한 보유할 수 있으면 PG 입점이 불가해서 유효기간을 둠(cash/CLAUDE.md 참고).
 * 소멸일(`CashWallet.expireDate`)은 잔액이 변동될 때마다 최종 활동일 기준으로 갱신되므로
 * (`CashService.renewExpiry`), 서비스를 계속 이용하는 사용자는 사실상 소멸되지 않음.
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

    /** 소멸 며칠 전에 사전 알림을 보낼지 — 안내 페이지 고지 문구와 일치시켜야 함 */
    @Value("${cash.expire-notice-days:30}")
    private int expireNoticeDays;

    /**
     * 매일 오전 4시 실행 — 정산(2시)/팀 회비 청구(3시) 배치보다 뒤에 돌려서,
     * 그날 정산·청구로 잔액이 변동된 지갑이 소멸 대상으로 잡히지 않도록 함.
     */
    @Scheduled(cron = "0 0 4 * * ?")
    @Transactional
    public void runDailyExpiry() {
        sendExpiryNotices();
        expireWallets();
    }

    /** 소멸 예정 사전 알림 */
    private void sendExpiryNotices() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime threshold = now.plusDays(expireNoticeDays);

        List<CashWallet> targets = walletRepository.findWalletsToNotifyExpiry(threshold, now);
        for (CashWallet wallet : targets) {
            try {
                notificationService.createNotification(
                        wallet.getUserUid(),
                        Notification.NotificationType.SYSTEM,
                        "캐시 소멸 예정 안내",
                        String.format("보유하신 캐시 %,d원이 %s에 소멸될 예정입니다. 소멸 전에 사용해주세요."
                                + " (캐시를 사용하거나 충전하시면 유효기간이 연장됩니다.)",
                                wallet.getBalance(), wallet.getExpireDate().format(DATE_FORMAT)),
                        wallet.getUid(),
                        "CASH",
                        "/cash-history");

                wallet.setExpireNoticeSent(true);
                walletRepository.save(wallet);
            } catch (Exception e) {
                // 한 건 실패가 나머지 대상 처리를 막지 않도록 개별 처리
                log.error("[CashExpiry] 소멸 예정 알림 실패 — walletUid={}, error={}",
                        wallet.getUid(), e.getMessage());
            }
        }
        if (!targets.isEmpty()) {
            log.info("[CashExpiry] 소멸 예정 알림 발송 — {}건", targets.size());
        }
    }

    /** 유효기간이 지난 잔액 소멸 처리 */
    private void expireWallets() {
        LocalDateTime now = LocalDateTime.now();
        List<CashWallet> targets = walletRepository.findWalletsToExpire(now);

        for (CashWallet wallet : targets) {
            try {
                int expiredAmount = wallet.getBalance();

                wallet.setBalance(0);
                // 소멸 후 다시 충전하면 renewExpiry가 새 기간을 잡아주므로 여기서는 비워둠
                wallet.setExpireDate(null);
                wallet.setExpireNoticeSent(false);
                walletRepository.save(wallet);

                transactionRepository.save(CashTransaction.builder()
                        .walletUid(wallet.getUid())
                        .userUid(wallet.getUserUid())
                        .type(CashTransaction.TransactionType.EXPIRE)
                        .amount(expiredAmount)
                        .balanceAfter(0)
                        .description("유효기간 만료로 소멸")
                        .referenceUid(wallet.getUid())
                        .referenceType("EXPIRE")
                        .status(CashTransaction.TransactionStatus.COMPLETED)
                        .build());

                notificationService.createNotification(
                        wallet.getUserUid(),
                        Notification.NotificationType.SYSTEM,
                        "캐시 소멸 안내",
                        String.format("유효기간이 만료되어 보유 캐시 %,d원이 소멸되었습니다.", expiredAmount),
                        wallet.getUid(),
                        "CASH",
                        "/cash-history");

                log.info("[CashExpiry] 소멸 처리 — walletUid={}, amount={}", wallet.getUid(), expiredAmount);
            } catch (Exception e) {
                log.error("[CashExpiry] 소멸 처리 실패 — walletUid={}, error={}",
                        wallet.getUid(), e.getMessage());
            }
        }
    }
}
