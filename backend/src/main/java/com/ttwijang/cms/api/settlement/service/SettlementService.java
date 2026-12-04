package com.ttwijang.cms.api.settlement.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.ttwijang.cms.api.settlement.dto.SettlementDto;
import com.ttwijang.cms.api.settlement.repository.SettlementConfigRepository;
import com.ttwijang.cms.api.settlement.repository.SettlementRepository;
import com.ttwijang.cms.api.settlement.repository.TeamPayoutAccountRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.entity.Settlement;
import com.ttwijang.cms.entity.Settlement.SettlementStatus;
import com.ttwijang.cms.entity.SettlementConfig;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamPayoutAccount;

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
    // 정산 수수료 기본값 — 수수료율 3.2%(카드 결제 수수료 보전) + 송금 1회당 500원(이니시스 지급대행 건당 수수료)
    private static final BigDecimal DEFAULT_FEE_RATE = new BigDecimal("3.20");
    private static final int DEFAULT_TRANSFER_FEE = 500;
    private static final BigDecimal MAX_FEE_RATE = new BigDecimal("30");
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    // SettlementRepository.SETTLEMENT_ITEMS의 itemType 값 — 통계 표시 순서
    private static final List<String> ITEM_TYPES = Arrays.asList("MATCH", "MONTHLY_FEE", "JOIN_FEE", "SPONSORSHIP");
    private static final List<SettlementStatus> PAYABLE = Arrays.asList(SettlementStatus.PENDING, SettlementStatus.FAILED);


    private final SettlementRepository settlementRepository;
    private final SettlementConfigRepository configRepository;
    private final TeamPayoutAccountRepository payoutAccountRepository;
    private final TeamRepository teamRepository;
    private final SettlementPayoutService payoutService;
    private final PlatformTransactionManager transactionManager;

    // ─────────────────────────────────────────────
    // 설정 관리
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public SettlementDto.ConfigResponse getConfig() {
        return toConfigResponse(loadConfig());
    }

    /** 정산서를 지금 만든다면 적용될 수수료 (팀 운영자 화면의 예상 지급액용) */
    @Transactional(readOnly = true)
    public Fee estimateFee(long grossAmount) {
        return Fee.of(grossAmount, loadConfig());
    }

    @Transactional
    public SettlementDto.ConfigResponse updateConfig(SettlementDto.ConfigUpdateRequest request) {
        SettlementConfig config = loadConfig();
        if (request.getSettlementDays() != null) {
            if (request.getSettlementDays() < 0 || request.getSettlementDays() > 30) {
                throw new IllegalArgumentException("정산 대기 일수는 0~30일입니다.");
            }
            config.setSettlementDays(request.getSettlementDays());
        }
        if (request.getAutoSettleEnabled() != null) config.setAutoSettleEnabled(request.getAutoSettleEnabled());
        if (request.getAutoSettleDay() != null) {
            if (request.getAutoSettleDay() < 1 || request.getAutoSettleDay() > 28) {
                throw new IllegalArgumentException("정산서 생성일은 1~28일입니다.");
            }
            config.setAutoSettleDay(request.getAutoSettleDay());
        }
        if (request.getAutoPayoutEnabled() != null) {
            if (request.getAutoPayoutEnabled() && !payoutService.isConfigured()) {
                throw new IllegalArgumentException("이니시스 지급대행 API KEY가 서버에 설정되지 않아 자동 지급을 켤 수 없습니다.");
            }
            config.setAutoPayoutEnabled(request.getAutoPayoutEnabled());
        }
        if (request.getFeeRate() != null) {
            if (request.getFeeRate().signum() < 0 || request.getFeeRate().compareTo(MAX_FEE_RATE) > 0
                    || request.getFeeRate().scale() > 2) {
                throw new IllegalArgumentException("정산 수수료율은 0~30%, 소수점 둘째 자리까지입니다.");
            }
            config.setFeeRate(request.getFeeRate());
        }
        if (request.getTransferFee() != null) {
            if (request.getTransferFee() < 0 || request.getTransferFee() > 10000) {
                throw new IllegalArgumentException("송금 수수료는 0~10,000원입니다.");
            }
            config.setTransferFee(request.getTransferFee());
        }
        if (request.getDescription() != null) config.setDescription(request.getDescription());
        return toConfigResponse(configRepository.save(config));
    }

    // ─────────────────────────────────────────────
    // 월별 집계
    // ─────────────────────────────────────────────

    /**
     * 월별 팀별 집계.
     * - 이 달 정산서가 있는 팀: 정산서에 담긴 원장 그대로 (금액이 바뀌지 않는다)
     * - 정산서가 없는 팀: 지금 정산서를 만들면 담길 건 (미정산 + 귀속일이 이 달 말 이전 — 지난달 이월분 포함)
     */
    @Transactional(readOnly = true)
    public List<SettlementDto.MonthlySummary> getMonthlySummary(String period) {
        String periodEnd = periodEnd(period);
        int days = getSettlementDays();

        Map<String, Settlement> settled = settlementRepository.findByPeriod(period).stream()
                .collect(Collectors.toMap(Settlement::getTeamUid, Function.identity()));
        Map<String, Map<String, long[]>> typeSums = new HashMap<>();
        for (Object[] r : settlementRepository.getSettledTypeSumsRaw(period)) {
            typeSums.computeIfAbsent((String) r[0], k -> new HashMap<>())
                    .put((String) r[1], new long[]{ toLong(r[2]), toLong(r[3]) });
        }

        List<SettlementDto.MonthlySummary> result = new ArrayList<>();
        for (Settlement s : settled.values()) {
            Map<String, long[]> sums = typeSums.getOrDefault(s.getUid(), Collections.emptyMap());
            result.add(SettlementDto.MonthlySummary.builder()
                    .teamUid(s.getTeamUid())
                    .teamName(s.getTeamName())
                    .ownerUid(s.getOwnerUid())
                    .bankName(s.getBankName())
                    .bankAccount(s.getBankAccount())
                    .grossAmount((long) s.ledgerAmount())
                    .feeRate(s.getFeeRate())
                    .feeAmount(s.getFeeAmount() != null ? s.getFeeAmount().longValue() : 0L)
                    .transferFee(s.getTransferFee() != null ? s.getTransferFee().longValue() : 0L)
                    .totalAmount(s.getTotalAmount().longValue())
                    .itemCount(s.getItemCount().longValue())
                    .matchAmount(sum(sums, "MATCH", 0)).matchCount(sum(sums, "MATCH", 1))
                    .monthlyFeeAmount(sum(sums, "MONTHLY_FEE", 0)).monthlyFeeCount(sum(sums, "MONTHLY_FEE", 1))
                    .joinFeeAmount(sum(sums, "JOIN_FEE", 0)).joinFeeCount(sum(sums, "JOIN_FEE", 1))
                    .sponsorshipAmount(sum(sums, "SPONSORSHIP", 0)).sponsorshipCount(sum(sums, "SPONSORSHIP", 1))
                    .period(period)
                    .alreadySettled(s.getStatus() == SettlementStatus.COMPLETED)
                    .settlementUid(s.getUid())
                    .status(s.getStatus())
                    .payoutDate(s.getPayoutDate())
                    .payoutResultCode(s.getPayoutResultCode())
                    .payoutResultMsg(s.getPayoutResultMsg())
                    .build());
        }

        SettlementConfig config = loadConfig();
        for (Object[] row : settlementRepository.getUnsettledSummaryRaw(periodEnd, days)) {
            String teamUid = (String) row[0];
            if (settled.containsKey(teamUid)) continue; // 이 달 정산서 이후 새로 생긴 건 → 다음 달 정산서로 이월
            // 정산서가 없는 팀은 "지금 만들면" 기준 — 현재 수수료 설정으로 예상 실지급액을 보여준다
            long gross = toLong(row[5]);
            Fee fee = Fee.of(gross, config);
            result.add(SettlementDto.MonthlySummary.builder()
                    .teamUid(teamUid)
                    .teamName((String) row[1])
                    .ownerUid((String) row[2])
                    .bankName((String) row[3])
                    .bankAccount((String) row[4])
                    .grossAmount(gross)
                    .feeRate(fee.rate)
                    .feeAmount((long) fee.feeAmount)
                    .transferFee((long) fee.transferFee)
                    .totalAmount(gross - fee.feeAmount - fee.transferFee)
                    .itemCount(toLong(row[6]))
                    .matchAmount(toLong(row[7])).matchCount(toLong(row[8]))
                    .monthlyFeeAmount(toLong(row[9])).monthlyFeeCount(toLong(row[10]))
                    .joinFeeAmount(toLong(row[11])).joinFeeCount(toLong(row[12]))
                    .sponsorshipAmount(toLong(row[13])).sponsorshipCount(toLong(row[14]))
                    .period(period)
                    .alreadySettled(false)
                    .build());
        }

        // 지급 계좌(서브몰) 등록 상태
        Map<String, TeamPayoutAccount> accounts = payoutAccountRepository
                .findByTeamUidIn(result.stream().map(SettlementDto.MonthlySummary::getTeamUid).collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(TeamPayoutAccount::getTeamUid, Function.identity()));
        for (SettlementDto.MonthlySummary m : result) {
            TeamPayoutAccount a = accounts.get(m.getTeamUid());
            if (a == null) continue;
            m.setPayoutAccountStatus(a.getStatus());
            m.setPayoutBankCode(a.getBankCode());
            m.setPayoutAccountNo(a.getAccountNo());
            m.setPayoutAccountHolder(a.getAccountHolder());
        }
        return result;
    }

    // ─────────────────────────────────────────────
    // 모달용 건별 내역 (특정 팀 + 기간)
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<SettlementDto.ItemResponse> getModalItems(String teamUid, String period) {
        List<Object[]> rows = settlementRepository.findByTeamUidAndPeriod(teamUid, period)
                .map(s -> settlementRepository.getSettledItemsRaw(s.getUid()))
                .orElseGet(() -> settlementRepository.getUnsettledItemsRaw(teamUid, periodEnd(period), getSettlementDays()));
        return rows.stream().map(this::toItemResponse).collect(Collectors.toList());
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
    // 정산서 생성 / 취소 / 수동 완료
    // ─────────────────────────────────────────────

    /**
     * 정산서 생성(PENDING). 미정산 건을 원장에 담고, **금액은 담긴 원장의 합계로만** 정한다.
     * 끝난 달만 만들 수 있다 — 진행 중인 달을 만들면 이후 결제가 다음 달로 밀려 헷갈린다.
     */
    @Transactional
    public SettlementDto.HistoryResponse createSettlement(SettlementDto.CreateRequest request) {
        return SettlementDto.HistoryResponse.from(createSettlementInternal(request.getTeamUid(), request.getPeriod()));
    }

    private Settlement createSettlementInternal(String teamUid, String period) {
        String periodEnd = periodEnd(period);
        if (!YearMonth.parse(period).isBefore(YearMonth.now(KST))) {
            throw new IllegalArgumentException("끝난 달만 정산할 수 있습니다.");
        }
        settlementRepository.findByTeamUidAndPeriod(teamUid, period)
                .ifPresent(s -> { throw new IllegalArgumentException("이미 해당 기간의 정산이 존재합니다."); });
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        Settlement settlement = settlementRepository.saveAndFlush(Settlement.builder()
                .teamUid(teamUid)
                .teamName(team.getName())
                .ownerUid(team.getOwnerUid())
                .bankName(team.getRefundBankName())
                .bankAccount(team.getRefundBankAccount())
                .totalAmount(0)
                .itemCount(0)
                .period(period)
                .status(SettlementStatus.PENDING)
                .build());

        settlementRepository.insertItems(settlement.getUid(), teamUid, periodEnd, getSettlementDays());
        Object[] sum = settlementRepository.sumItemsRaw(settlement.getUid()).get(0);
        long gross = toLong(sum[0]);
        if (toLong(sum[2]) == 0 || gross <= 0) {
            // 예외로 트랜잭션 전체 롤백 → 원장에 담았던 건도 풀린다 (환불만 있는 등 순액 0 이하는 다음 달로 이월)
            throw new IllegalArgumentException("해당 기간에 정산할 금액이 없습니다.");
        }
        Fee fee = Fee.of(gross, loadConfig());
        long payout = gross - fee.feeAmount - fee.transferFee;
        if (payout <= 0) {
            // 수수료를 떼면 남는 게 없는 소액 → 정산서를 만들지 않고 다음 달로 이월(쌓이면 그때 지급)
            throw new IllegalArgumentException("수수료를 제외하면 지급할 금액이 없습니다(총 " + gross + "원). 다음 달로 이월됩니다.");
        }
        settlement.setGrossAmount(Math.toIntExact(gross));
        settlement.setFeeRate(fee.rate);
        settlement.setFeeAmount(fee.feeAmount);
        settlement.setTransferFee(fee.transferFee);
        settlement.setTotalAmount(Math.toIntExact(payout));
        settlement.setItemCount(Math.toIntExact(toLong(sum[1])));
        Settlement saved = settlementRepository.save(settlement);
        log.info("[Settlement] 정산서 생성 — uid={}, team={}, period={}, 총액={}, 수수료={}({}%), 송금수수료={}, 실지급={}, 원장 {}행",
                saved.getUid(), saved.getTeamName(), period, gross, fee.feeAmount, fee.rate, fee.transferFee, payout, toLong(sum[2]));
        return saved;
    }

    /**
     * 정산서 취소 — 지급 전(PENDING/FAILED)만. 담겼던 건은 원장에서 풀려 다음 정산서에 다시 담긴다.
     *
     * 행 잠금으로 읽는다(2026-12-01). 예전엔 일반 조회로 PENDING을 확인한 뒤 삭제해서, 그 사이 지급 요청이
     * REQUESTING으로 바꿔 이니시스에 접수시켜도 정산서·원장이 지워졌다 → 돈은 나가는데 원장이 풀려 다음 달에 또 지급.
     * 지금은 지급 요청의 조건부 UPDATE가 이 잠금을 기다렸다가 행이 없어 실패하거나, 취소가 REQUESTING을 보고 거부한다.
     */
    @Transactional
    public void cancelSettlement(String uid) {
        Settlement s = settlementRepository.findByUidForUpdate(uid)
                .orElseThrow(() -> new IllegalArgumentException("정산 내역을 찾을 수 없습니다."));
        if (!PAYABLE.contains(s.getStatus())) {
            throw new IllegalArgumentException("지급 전(대기/실패) 정산서만 취소할 수 있습니다.");
        }
        // 실패 처리된 이니시스 요청이 실제로는 송금됐는데 취소하면, 원장이 풀려 다음 정산서로 같은 돈이 또 나간다.
        // 잠금(첫 조회) 뒤에 확인한다 — 먼저 다른 조회로 읽어 두면 잠금 쿼리가 그 옛 객체를 돌려준다(open-in-view).
        payoutService.checkNotRemitted(s);
        int released = settlementRepository.deleteItems(uid);
        settlementRepository.delete(s);
        log.info("[Settlement] 정산서 취소 — uid={}, team={}, period={}, 원장 {}행 해제", uid, s.getTeamName(), s.getPeriod(), released);
    }

    /**
     * 수동 이체 완료 — 관리자가 은행에서 직접 이체한 뒤 기록. 이니시스 지급이 진행 중(REQUESTING/REQUESTED)이면 막는다
     * (수동으로 또 보내면 이중 지급).
     */
    @Transactional
    public SettlementDto.HistoryResponse completeSettlement(String uid, SettlementDto.CompleteRequest request) {
        Settlement settlement = settlementRepository.findById(uid)
                .orElseThrow(() -> new IllegalArgumentException("정산 내역을 찾을 수 없습니다."));
        if (!PAYABLE.contains(settlement.getStatus())) {
            throw new IllegalArgumentException("이니시스 지급이 진행 중이거나 이미 완료된 정산입니다.");
        }
        // 실패 처리된 이니시스 요청이 실제로는 송금됐다면 수동 이체 = 이중 지급
        if (settlement.getStatus() == SettlementStatus.FAILED && payoutService.isConfigured()) {
            payoutService.checkPreviousAttempt(uid);
        }
        payoutService.verifyAmount(settlement);
        if (settlementRepository.transitionStatus(uid, PAYABLE, SettlementStatus.COMPLETED) != 1) {
            throw new IllegalArgumentException("다른 요청이 먼저 처리했습니다. 새로고침 후 확인해주세요.");
        }
        settlement = settlementRepository.findById(uid).orElseThrow();
        log.info("[Settlement] 수동 이체 완료 처리 — uid={}, team={}, amount={}",
                settlement.getUid(), settlement.getTeamName(), settlement.getTotalAmount());

        settlement.setPayoutMethod("MANUAL");
        settlement.setSettledAt(LocalDateTime.now());
        settlement.setAdminNote(request.getAdminNote());
        Settlement saved = settlementRepository.save(settlement);
        payoutService.recordPayout(saved);
        payoutService.notifyCompleted(saved);
        return SettlementDto.HistoryResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<SettlementDto.HistoryResponse> getHistory(Pageable pageable) {
        return settlementRepository.findAllByOrderByCreatedDateDesc(pageable)
                .map(SettlementDto.HistoryResponse::from);
    }

    // ─────────────────────────────────────────────
    // 월 정산 일괄 처리 (수동 실행 + 매월 자동)
    // ─────────────────────────────────────────────

    /**
     * 해당 월 정산서를 팀별로 만들고(팀마다 별도 트랜잭션 — 한 팀 실패가 다른 팀에 영향 없음),
     * requestPayout이면 서브몰 등록된 팀은 이니시스 지급까지 요청한다. 이미 있는 PENDING 정산서도 지급 대상에 포함.
     */
    public SettlementDto.BatchResult runMonthlyBatch(String period, boolean requestPayout) {
        int days = getSettlementDays();
        String periodEnd = periodEnd(period);
        int created = 0, skipped = 0, requested = 0, payoutFailed = 0;

        for (Object[] row : settlementRepository.getUnsettledSummaryRaw(periodEnd, days)) {
            String teamUid = (String) row[0];
            if (settlementRepository.findByTeamUidAndPeriod(teamUid, period).isPresent()) continue;
            try {
                newTransaction().execute(status -> createSettlementInternal(teamUid, period));
                created++;
            } catch (Exception e) {
                skipped++;
                log.warn("[AutoSettle] 정산서 생성 건너뜀 — teamUid={}, 사유={}", teamUid, e.getMessage());
            }
        }

        if (requestPayout) {
            for (Settlement s : settlementRepository.findByPeriod(period)) {
                if (s.getStatus() != SettlementStatus.PENDING) continue;
                boolean registered = payoutAccountRepository.findByTeamUid(s.getTeamUid())
                        .map(a -> a.getStatus() == TeamPayoutAccount.RegisterStatus.REGISTERED)
                        .orElse(false);
                if (!registered) {
                    log.info("[AutoSettle] 지급 계좌 미등록 — 지급 요청 생략, team={}", s.getTeamName());
                    continue;
                }
                try {
                    SettlementDto.HistoryResponse r = payoutService.requestPayout(s.getUid(), null, null);
                    if (r.getStatus() == SettlementStatus.REQUESTED) requested++;
                    else payoutFailed++;
                } catch (Exception e) {
                    payoutFailed++;
                    log.error("[AutoSettle] 지급 요청 실패 — uid={}, team={}, 사유={}", s.getUid(), s.getTeamName(), e.getMessage());
                }
            }
        }

        log.info("[AutoSettle] period={} — 생성 {}, 건너뜀 {}, 지급요청 {}, 지급실패/확인필요 {}",
                period, created, skipped, requested, payoutFailed);
        return SettlementDto.BatchResult.builder()
                .period(period).created(created).skipped(skipped)
                .payoutRequested(requested).payoutFailed(payoutFailed)
                .build();
    }

    /**
     * 매일 02:00 — 오늘이 autoSettleDay면 전월 정산서 생성, autoPayoutEnabled면 이니시스 지급까지 요청.
     * 지급은 익일지급이라 실제 송금은 다음 영업일이고, 결과는 SettlementPayoutService.scheduledSync가 반영한다.
     * ⚠️ 이 배치가 COMPLETED로 찍는 일은 없다 — 완료는 송금결과(clPay=01) 확인 또는 관리자 수동 이체 완료로만.
     */
    @Scheduled(cron = "0 0 2 * * ?", zone = "Asia/Seoul")
    public void runAutoMonthlySettle() {
        SettlementConfig config = configRepository.findById(CONFIG_ID).orElse(null);
        if (config == null
                || !Boolean.TRUE.equals(config.getAutoSettleEnabled())
                || config.getAutoSettleDay() == null) {
            return;
        }
        LocalDate today = LocalDate.now(KST);
        if (today.getDayOfMonth() != config.getAutoSettleDay()) return;

        String period = YearMonth.from(today).minusMonths(1).toString();
        boolean autoPayout = Boolean.TRUE.equals(config.getAutoPayoutEnabled()) && payoutService.isConfigured();
        log.info("[AutoSettle] 월별 정산 시작 — period={}, 자동지급={}", period, autoPayout);
        runMonthlyBatch(period, autoPayout);
    }

    // ─────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────

    private SettlementConfig loadConfig() {
        return configRepository.findById(CONFIG_ID)
                .orElse(SettlementConfig.builder()
                        .id(CONFIG_ID)
                        .settlementDays(DEFAULT_SETTLEMENT_DAYS)
                        .autoSettleEnabled(false)
                        .autoSettleDay(DEFAULT_AUTO_SETTLE_DAY)
                        .autoPayoutEnabled(false)
                        .feeRate(DEFAULT_FEE_RATE)
                        .transferFee(DEFAULT_TRANSFER_FEE)
                        .description("")
                        .build());
    }

    private SettlementDto.ConfigResponse toConfigResponse(SettlementConfig config) {
        return SettlementDto.ConfigResponse.builder()
                .settlementDays(config.getSettlementDays())
                .autoSettleEnabled(config.getAutoSettleEnabled())
                .autoSettleDay(config.getAutoSettleDay())
                .autoPayoutEnabled(Boolean.TRUE.equals(config.getAutoPayoutEnabled()))
                .feeRate(config.getFeeRate())
                .transferFee(config.getTransferFee())
                .description(config.getDescription())
                .payoutApiConfigured(payoutService.isConfigured())
                .build();
    }

    /** 정산서 1건에 적용할 수수료 — 수수료율은 합계에 한 번(버림), 송금 수수료는 정액 */
    public static final class Fee {
        public final BigDecimal rate;
        public final int feeAmount;
        public final int transferFee;

        private Fee(BigDecimal rate, int feeAmount, int transferFee) {
            this.rate = rate;
            this.feeAmount = feeAmount;
            this.transferFee = transferFee;
        }

        public static Fee of(long gross, SettlementConfig config) {
            BigDecimal rate = config.getFeeRate() != null ? config.getFeeRate() : BigDecimal.ZERO;
            int transfer = config.getTransferFee() != null ? config.getTransferFee() : 0;
            return new Fee(rate, Settlement.feeOf(gross, rate), transfer);
        }
    }

    private int getSettlementDays() {
        return configRepository.findById(CONFIG_ID)
                .map(SettlementConfig::getSettlementDays)
                .orElse(DEFAULT_SETTLEMENT_DAYS);
    }

    /** "2026-09" → "2026-10-01" (귀속일 비교용, 미포함 상한) */
    private static String periodEnd(String period) {
        try {
            return YearMonth.parse(period).plusMonths(1).atDay(1).toString();
        } catch (DateTimeParseException | NullPointerException e) {
            throw new IllegalArgumentException("기간 형식이 올바르지 않습니다 (YYYY-MM).");
        }
    }

    private TransactionTemplate newTransaction() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return tx;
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

    private static long sum(Map<String, long[]> sums, String type, int index) {
        long[] v = sums.get(type);
        return v != null ? v[index] : 0L;
    }

    private static Long toLong(Object value) {
        return value != null ? ((Number) value).longValue() : 0L;
    }

    private static String blankToNull(String value) {
        return (value != null && !value.isEmpty()) ? value : null;
    }
}
