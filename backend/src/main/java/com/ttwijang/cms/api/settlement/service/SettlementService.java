package com.ttwijang.cms.api.settlement.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.settlement.dto.SettlementDto;
import com.ttwijang.cms.api.settlement.repository.SettlementConfigRepository;
import com.ttwijang.cms.api.settlement.repository.SettlementRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.Settlement;
import com.ttwijang.cms.entity.SettlementConfig;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class SettlementService {

    private static final long CONFIG_ID = 1L;
    private static final int DEFAULT_SETTLEMENT_DAYS = 3;
    // 이니시스 가맹점 정산금 입금일(매월 8일) 이후로 잡아야 이체할 재원이 있다
    private static final int DEFAULT_AUTO_SETTLE_DAY = 10;
    // SettlementRepository.SETTLEMENT_ITEMS의 itemType 값 — 통계 표시 순서
    private static final List<String> ITEM_TYPES = Arrays.asList("MATCH", "MONTHLY_FEE", "JOIN_FEE");


    private final SettlementRepository settlementRepository;
    private final SettlementConfigRepository configRepository;
    private final TeamRepository teamRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    // ─────────────────────────────────────────────
    // 설정 관리
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public SettlementDto.ConfigResponse getConfig() {
        SettlementConfig config = configRepository.findById(CONFIG_ID)
                .orElse(SettlementConfig.builder()
                        .id(CONFIG_ID)
                        .settlementDays(DEFAULT_SETTLEMENT_DAYS)
                        .autoSettleEnabled(false)
                        .autoSettleDay(DEFAULT_AUTO_SETTLE_DAY)
                        .description("")
                        .build());
        return SettlementDto.ConfigResponse.builder()
                .settlementDays(config.getSettlementDays())
                .autoSettleEnabled(config.getAutoSettleEnabled())
                .autoSettleDay(config.getAutoSettleDay())
                .description(config.getDescription())
                .build();
    }

    @Transactional
    public SettlementDto.ConfigResponse updateConfig(SettlementDto.ConfigUpdateRequest request) {
        SettlementConfig config = configRepository.findById(CONFIG_ID)
                .orElse(SettlementConfig.builder().id(CONFIG_ID).build());
        if (request.getSettlementDays() != null) config.setSettlementDays(request.getSettlementDays());
        if (request.getAutoSettleEnabled() != null) config.setAutoSettleEnabled(request.getAutoSettleEnabled());
        if (request.getAutoSettleDay() != null) config.setAutoSettleDay(request.getAutoSettleDay());
        if (request.getDescription() != null) config.setDescription(request.getDescription());
        config = configRepository.save(config);
        return SettlementDto.ConfigResponse.builder()
                .settlementDays(config.getSettlementDays())
                .autoSettleEnabled(config.getAutoSettleEnabled())
                .autoSettleDay(config.getAutoSettleDay())
                .description(config.getDescription())
                .build();
    }

    // ─────────────────────────────────────────────
    // 월별 집계
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<SettlementDto.MonthlySummary> getMonthlySummary(String period) {
        int days = getSettlementDays();
        List<Object[]> rows = settlementRepository.getMonthlyRawSummary(period, days);

        return rows.stream().map(row -> {
            String teamUid   = (String) row[0];
            String teamName  = (String) row[1];
            String ownerUid  = (String) row[2];
            String bankName  = (String) row[3];
            String bankAcct  = (String) row[4];
            Long totalAmount = ((Number) row[5]).longValue();
            Long itemCount   = ((Number) row[6]).longValue();

            Settlement existing = settlementRepository.findByTeamUidAndPeriod(teamUid, period).orElse(null);

            return SettlementDto.MonthlySummary.builder()
                    .teamUid(teamUid)
                    .teamName(teamName)
                    .ownerUid(ownerUid)
                    .bankName(bankName)
                    .bankAccount(bankAcct)
                    .totalAmount(totalAmount)
                    .itemCount(itemCount)
                    .matchAmount(toLong(row[7]))
                    .matchCount(toLong(row[8]))
                    .monthlyFeeAmount(toLong(row[9]))
                    .monthlyFeeCount(toLong(row[10]))
                    .joinFeeAmount(toLong(row[11]))
                    .joinFeeCount(toLong(row[12]))
                    .period(period)
                    .alreadySettled(existing != null && existing.getStatus() == Settlement.SettlementStatus.COMPLETED)
                    .settlementUid(existing != null ? existing.getUid() : null)
                    .build();
        }).collect(Collectors.toList());
    }

    // ─────────────────────────────────────────────
    // 모달용 건별 내역 (특정 팀 + 기간)
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<SettlementDto.ItemResponse> getModalItems(String teamUid, String period) {
        int days = getSettlementDays();
        return settlementRepository.getModalItemsRaw(teamUid, period, days)
                .stream()
                .map(this::toItemResponse)
                .collect(Collectors.toList());
    }

    // ─────────────────────────────────────────────
    // 건별 내역 (탭, 페이징)
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Page<SettlementDto.ItemResponse> getDetailItems(String teamName, String startDate, String endDate,
            String itemType, String orderBy, Pageable pageable) {
        int days = getSettlementDays();
        String start = startDate + " 00:00:00";
        String end   = endDate   + " 23:59:59";

        return settlementRepository.getDetailItemsRaw(blankToNull(teamName), start, end, days,
                        blankToNull(itemType), orderBy != null ? orderBy : "DATE_DESC", pageable)
                .map(this::toItemResponse);
    }

    /** 건별 내역 탭 상단 통계 — 구분 필터와 무관하게 3종 모두(없는 구분은 0건으로) 돌려준다. */
    @Transactional(readOnly = true)
    public List<SettlementDto.ItemStat> getItemStats(String teamName, String startDate, String endDate) {
        int days = getSettlementDays();
        Map<String, Object[]> byType = settlementRepository
                .getItemStatsRaw(blankToNull(teamName), startDate + " 00:00:00", endDate + " 23:59:59", days)
                .stream()
                .collect(Collectors.toMap(r -> (String) r[0], r -> r));

        return ITEM_TYPES.stream()
                .map(type -> {
                    Object[] row = byType.get(type);
                    return SettlementDto.ItemStat.builder()
                            .itemType(type)
                            .itemCount(row != null ? toLong(row[1]) : 0L)
                            .totalAmount(row != null ? toLong(row[2]) : 0L)
                            .build();
                })
                .collect(Collectors.toList());
    }

    // ─────────────────────────────────────────────
    // 정산 완료 처리 (관리자가 은행에서 직접 이체 후 기록)
    // ─────────────────────────────────────────────

    @Transactional
    public SettlementDto.HistoryResponse createSettlement(SettlementDto.CreateRequest request) {
        settlementRepository.findByTeamUidAndPeriod(request.getTeamUid(), request.getPeriod())
                .ifPresent(s -> { throw new IllegalArgumentException("이미 해당 기간의 정산이 존재합니다."); });

        int days = getSettlementDays();
        List<Object[]> rows = settlementRepository.getMonthlyRawSummary(request.getPeriod(), days);
        Object[] matched = rows.stream()
                .filter(r -> request.getTeamUid().equals(r[0]))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("해당 기간에 정산할 거래 내역이 없습니다."));

        Settlement settlement = Settlement.builder()
                .teamUid((String) matched[0])
                .teamName((String) matched[1])
                .ownerUid((String) matched[2])
                .bankName((String) matched[3])
                .bankAccount((String) matched[4])
                .totalAmount(((Number) matched[5]).intValue())
                .itemCount(((Number) matched[6]).intValue())
                .period(request.getPeriod())
                .status(Settlement.SettlementStatus.PENDING)
                .build();

        return toHistoryResponse(settlementRepository.save(settlement));
    }

    @Transactional
    public SettlementDto.HistoryResponse completeSettlement(String uid, SettlementDto.CompleteRequest request) {
        Settlement settlement = settlementRepository.findById(uid)
                .orElseThrow(() -> new IllegalArgumentException("정산 내역을 찾을 수 없습니다."));

        // 지급은 관리자가 은행에서 직접 이체한다 — 이 호출은 "이체를 마쳤다"는 기록일 뿐 돈을 보내지 않는다.
        // (2026-09 이전에는 Toss 페이아웃 API로 실제 이체까지 했으나 제거함 — settlement/CLAUDE.md 참고)
        if (settlement.getBankAccount() == null || settlement.getBankAccount().isEmpty()) {
            throw new IllegalArgumentException("정산 계좌 정보가 없습니다. 팀 운영자가 환불 계좌를 등록해야 합니다.");
        }
        log.info("[Settlement] 정산 완료 처리 — uid={}, team={}, amount={}, 계좌={} {}",
                settlement.getUid(), settlement.getTeamName(), settlement.getTotalAmount(),
                settlement.getBankName(), settlement.getBankAccount());

        settlement.setStatus(Settlement.SettlementStatus.COMPLETED);
        settlement.setSettledAt(LocalDateTime.now());
        settlement.setAdminNote(request.getAdminNote());

        Settlement saved = settlementRepository.save(settlement);

        // 팀 관리자에게 정산 완료 알림 발송
        if (saved.getOwnerUid() != null) {
            notificationService.createNotification(
                    saved.getOwnerUid(),
                    Notification.NotificationType.SYSTEM,
                    "정산이 완료되었습니다",
                    saved.getTeamName() + " 팀의 " + saved.getPeriod() + " 정산이 완료되었습니다. "
                            + "금액: " + String.format("%,d", saved.getTotalAmount()) + "원",
                    saved.getUid(),
                    "SETTLEMENT",
                    "/mypage"
            );
        }

        return toHistoryResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<SettlementDto.HistoryResponse> getHistory(Pageable pageable) {
        return settlementRepository.findAllByOrderByCreatedDateDesc(pageable)
                .map(this::toHistoryResponse);
    }

    // ─────────────────────────────────────────────
    // 월별 정산서 자동 생성 스케줄러 (매일 오전 2시 실행) — 생성만 하고 지급/완료는 수동
    // ─────────────────────────────────────────────

    @Scheduled(cron = "0 0 2 * * ?")
    @Transactional
    public void runAutoMonthlySettle() {
        SettlementConfig config = configRepository.findById(CONFIG_ID).orElse(null);
        if (config == null
                || !Boolean.TRUE.equals(config.getAutoSettleEnabled())
                || config.getAutoSettleDay() == null) {
            return;
        }

        int today = LocalDate.now().getDayOfMonth();
        if (today != config.getAutoSettleDay()) return;

        // 전월 기준 period (예: 오늘이 2026-04-01이면 → "2026-03")
        String period = LocalDate.now().minusMonths(1)
                .format(DateTimeFormatter.ofPattern("yyyy-MM"));

        log.info("[AutoSettle] 월별 정산서 생성 시작 — period={}", period);

        int days = config.getSettlementDays() != null ? config.getSettlementDays() : DEFAULT_SETTLEMENT_DAYS;
        List<Object[]> rows = settlementRepository.getMonthlyRawSummary(period, days);

        for (Object[] row : rows) {
            String teamUid = (String) row[0];
            try {
                // 이미 정산된 팀은 건너뜀
                boolean alreadyDone = settlementRepository.findByTeamUidAndPeriod(teamUid, period)
                        .map(s -> s.getStatus() == Settlement.SettlementStatus.COMPLETED)
                        .orElse(false);
                if (alreadyDone) continue;

                // PENDING 상태로 정산 생성 (없으면 신규 생성)
                Settlement settlement = settlementRepository.findByTeamUidAndPeriod(teamUid, period)
                        .orElseGet(() -> {
                            Settlement s = Settlement.builder()
                                    .teamUid((String) row[0])
                                    .teamName((String) row[1])
                                    .ownerUid((String) row[2])
                                    .bankName((String) row[3])
                                    .bankAccount((String) row[4])
                                    .totalAmount(((Number) row[5]).intValue())
                                    .itemCount(((Number) row[6]).intValue())
                                    .period(period)
                                    .status(Settlement.SettlementStatus.PENDING)
                                    .build();
                            return settlementRepository.save(s);
                        });

                // ⚠️ 여기서 COMPLETED로 찍으면 안 된다 — 지급은 관리자가 은행에서 직접 하므로,
                // 자동으로 완료 처리하면 **돈을 보내지 않은 정산이 완료로 남는다.**
                // 이 배치는 관리자가 처리할 정산서를 PENDING으로 만들어 두는 것까지만 한다.
                // (팀 운영자 알림도 실제 이체가 끝난 completeSettlement에서만 발송)
                log.info("[AutoSettle] 정산서 생성 — teamUid={}, amount={} (관리자 이체 대기)",
                        teamUid, settlement.getTotalAmount());
            } catch (Exception e) {
                log.error("[AutoSettle] 정산서 생성 실패 — teamUid={}, error={}", teamUid, e.getMessage());
            }
        }

        log.info("[AutoSettle] 월별 정산서 생성 종료 — period={}, 처리팀수={}", period, rows.size());
    }

    // ─────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────

    private int getSettlementDays() {
        return configRepository.findById(CONFIG_ID)
                .map(SettlementConfig::getSettlementDays)
                .orElse(DEFAULT_SETTLEMENT_DAYS);
    }

    private SettlementDto.ItemResponse toItemResponse(Object[] row) {
        return SettlementDto.ItemResponse.builder()
                .teamName((String) row[0])
                .stadiumName((String) row[1])
                .matchDate((String) row[2])
                .userName((String) row[3])
                .amount(((Number) row[4]).intValue())
                .createdDate(row[5] != null ? ((java.sql.Timestamp) row[5]).toLocalDateTime() : null)
                .itemType((String) row[6])
                .build();
    }

    private static Long toLong(Object value) {
        return value != null ? ((Number) value).longValue() : 0L;
    }

    private static String blankToNull(String value) {
        return (value != null && !value.isEmpty()) ? value : null;
    }

    private SettlementDto.HistoryResponse toHistoryResponse(Settlement s) {
        return SettlementDto.HistoryResponse.builder()
                .uid(s.getUid())
                .teamUid(s.getTeamUid())
                .teamName(s.getTeamName())
                .ownerUid(s.getOwnerUid())
                .bankName(s.getBankName())
                .bankAccount(s.getBankAccount())
                .totalAmount(s.getTotalAmount())
                .itemCount(s.getItemCount())
                .period(s.getPeriod())
                .status(s.getStatus())
                .settledAt(s.getSettledAt())
                .adminNote(s.getAdminNote())
                .createdDate(s.getCreatedDate())
                .build();
    }
}
