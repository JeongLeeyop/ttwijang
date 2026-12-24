package com.ttwijang.cms.api.settlement.service;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.settlement.dto.SettlementDto;
import com.ttwijang.cms.api.settlement.repository.SettlementRepository;
import com.ttwijang.cms.api.settlement.repository.TeamPayoutAccountRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.Settlement;
import com.ttwijang.cms.entity.Settlement.SettlementStatus;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamPayoutAccount;
import com.ttwijang.cms.entity.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 이니시스 지급대행으로 팀에 실제 송금한다. (정산서 생성·집계는 SettlementService)
 *
 * 돈이 나가는 경로라 아래 원칙을 지킨다 — settlement/CLAUDE.md "지급 안전장치" 참고.
 * 1. 외부 API 호출은 DB 트랜잭션 밖에서 한다. 호출 **전에** REQUESTING을 커밋해 두므로, 서버가 호출 도중 죽어도
 *    "요청했는지 모름" 상태가 DB에 남는다(PENDING으로 남아 재요청되는 일이 없다).
 * 2. 상태 전이는 조건부 UPDATE(transitionStatus)로 — 동시에 두 번 눌러도 한 번만 나간다.
 * 3. 응답을 못 받은 요청(UncertainResultException)은 자동 재시도하지 않는다.
 * 4. 지급 금액은 원장(settlement_item) 합계와 정산서 금액이 일치할 때만 보낸다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SettlementPayoutService {

    /** 실패 처리 뒤 늦게 도착한 지급 요청 응답이 "접수"였다는 표시 — checkPreviousAttempt가 재요청·수동 이체를 막는 기준 */
    private static final String LATE_ACCEPTED_MSG_PREFIX = "⚠️ 실패 처리 뒤";

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final List<SettlementStatus> PAYABLE = Arrays.asList(SettlementStatus.PENDING, SettlementStatus.FAILED);
    private static final List<SettlementStatus> IN_FLIGHT = Arrays.asList(SettlementStatus.REQUESTING, SettlementStatus.REQUESTED);
    /** 지급일이 지났는데 송금결과가 없는 REQUESTED 건 표시 — 관리자 화면이 이 문구로 '미송금'을 판단하지 않는다(지급일로 판단) */
    private static final String UNREMITTED_MSG =
            "지급일이 지났는데 송금결과가 없습니다(잔액 부족 등) — 이니시스 확인 후 '미송금 처리'로 재요청하세요";

    /** 이니시스 AML 문서의 은행코드표 (3자리) → 은행명. 앱(client/src/utils/banks.ts)·관리자(settlement/index.vue)와 같은 목록 */
    public static final Map<String, String> BANKS;
    static {
        String[][] banks = {
            {"002", "산업은행"}, {"003", "기업은행"}, {"004", "국민은행"}, {"007", "수협은행"}, {"011", "NH농협은행"},
            {"020", "우리은행"}, {"023", "SC제일은행"}, {"027", "한국씨티은행"}, {"031", "iM뱅크"}, {"032", "부산은행"},
            {"034", "광주은행"}, {"035", "제주은행"}, {"037", "전북은행"}, {"039", "경남은행"}, {"045", "새마을금고"},
            {"048", "신협"}, {"050", "저축은행"}, {"064", "산림조합"}, {"071", "우체국"}, {"081", "하나은행"},
            {"088", "신한은행"}, {"089", "케이뱅크"}, {"090", "카카오뱅크"}, {"092", "토스뱅크"},
            {"209", "유안타증권"}, {"218", "KB증권"}, {"227", "다올투자증권"}, {"238", "미래에셋증권"}, {"240", "삼성증권"},
            {"243", "한국투자증권"}, {"247", "NH투자증권"}, {"261", "교보증권"}, {"262", "iM증권"}, {"263", "현대차증권"},
            {"264", "키움증권"}, {"265", "LS증권"}, {"266", "SK증권"}, {"267", "대신증권"}, {"269", "한화투자증권"},
            {"270", "하나증권"}, {"271", "토스증권"}, {"278", "신한투자증권"}, {"279", "DB금융투자"}, {"280", "유진투자증권"},
            {"287", "메리츠증권"},
        };
        Map<String, String> m = new java.util.LinkedHashMap<>();
        for (String[] b : banks) m.put(b[0], b[1]);
        BANKS = Collections.unmodifiableMap(m);
    }
    public static final List<String> BANK_CODES = List.copyOf(BANKS.keySet());

    /** 예금주명 입력 가능 문자 — [한글] [영문] [숫자] [공백] [( )] [&] [/] [-] ['] [,] [.] [·] */
    private static final Pattern HOLDER_PATTERN = Pattern.compile("^[가-힣ㄱ-ㅎㅏ-ㅣa-zA-Z0-9 ()&/\\-',.·]+$");
    private static final Pattern DIGITS = Pattern.compile("^[0-9]+$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final SettlementRepository settlementRepository;
    private final TeamPayoutAccountRepository accountRepository;
    private final TeamRepository teamRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final CashService cashService;
    private final InicisPayoutClient payoutClient;
    private final PlatformTransactionManager transactionManager;

    // ─────────────────────────────────────────────
    // 팀 지급 계좌(서브몰)
    // ─────────────────────────────────────────────

    public SettlementDto.PayoutAccountResponse getPayoutAccount(String teamUid) {
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        TeamPayoutAccount account = accountRepository.findByTeamUid(teamUid).orElse(null);

        SettlementDto.PayoutAccountResponse.PayoutAccountResponseBuilder res = SettlementDto.PayoutAccountResponse.builder()
                .teamUid(teamUid)
                .teamName(team.getName())
                .teamRefundBankName(team.getRefundBankName())
                .teamRefundBankAccount(team.getRefundBankAccount());

        if (account != null) {
            return res.saved(true)
                    .mallId(account.getMallId())
                    .companyName(account.getCompanyName())
                    .businessNo(account.getBusinessNo())
                    .bossName(account.getBossName())
                    .accountHolder(account.getAccountHolder())
                    .bankCode(account.getBankCode())
                    .accountNo(account.getAccountNo())
                    .phone(account.getPhone())
                    .email(account.getEmail())
                    .birthDate(account.getBirthDate())
                    .status(account.getStatus())
                    .resultCode(account.getResultCode())
                    .resultMsg(account.getResultMsg())
                    .registeredAt(account.getRegisteredAt())
                    .build();
        }

        // 처음 등록 — 팀/운영자 정보로 미리 채워 준다 (관리자가 확인 후 저장)
        User owner = team.getOwnerUid() != null ? userRepository.findByUid(team.getOwnerUid()).orElse(null) : null;
        return res.saved(false)
                .companyName(team.getName())
                .bossName(owner != null ? owner.getActualName() : null)
                .accountHolder(owner != null ? owner.getActualName() : null)
                .accountNo(team.getRefundBankAccount() != null ? team.getRefundBankAccount().replaceAll("[^0-9]", "") : null)
                .phone(owner != null && owner.getConcatNumber() != null ? owner.getConcatNumber().replaceAll("[^0-9]", "") : null)
                .email(owner != null ? owner.getEmail() : null)
                .birthDate(owner != null && owner.getBirth() != null ? owner.getBirth().format(YMD) : null)
                .build();
    }

    /**
     * 지급 계좌 저장 후 이니시스에 서브몰 등록(최초)/수정을 바로 요청한다.
     * 이 팀의 지급이 진행 중(REQUESTING/REQUESTED)이면 바꿀 수 없다 — 요청 중에 계좌가 바뀌면 어디로 나갔는지 꼬인다.
     */
    public SettlementDto.PayoutAccountResponse savePayoutAccount(String teamUid, SettlementDto.PayoutAccountRequest req) {
        requireConfigured();
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (!settlementRepository.findByTeamUidAndStatusIn(teamUid, IN_FLIGHT).isEmpty()) {
            throw new IllegalArgumentException("이 팀의 지급이 진행 중이라 계좌를 바꿀 수 없습니다. 송금 결과 확인 후 수정해주세요.");
        }
        TeamPayoutAccount input = validateAccount(req);

        // 1) 저장 (mallId 발급 포함)
        TeamPayoutAccount saved = inNewTransaction(status -> {
            TeamPayoutAccount account = accountRepository.findByTeamUid(teamUid)
                    .orElseGet(() -> TeamPayoutAccount.builder().teamUid(teamUid).build());
            account.setCompanyName(input.getCompanyName() != null ? input.getCompanyName() : team.getName());
            account.setBusinessNo(input.getBusinessNo());
            account.setBossName(input.getBossName());
            account.setAccountHolder(input.getAccountHolder());
            account.setBankCode(input.getBankCode());
            account.setAccountNo(input.getAccountNo());
            account.setPhone(input.getPhone());
            account.setEmail(input.getEmail());
            account.setBirthDate(input.getBirthDate());
            // 이니시스 반영 전까지는 지급 불가 상태로 둔다
            account.setStatus(TeamPayoutAccount.RegisterStatus.NOT_REGISTERED);
            account = accountRepository.saveAndFlush(account);
            if (account.getMallId() == null) {
                account.setMallId(String.format("TW%08d", account.getId()));
                account = accountRepository.saveAndFlush(account);
            }
            return account;
        });

        // 2) 이니시스 반영 — 한 번이라도 등록 성공했으면 UPD, 아니면 INS.
        //    INS가 EM04(이미 사용중인 ID)면 이전 INS가 응답만 못 받고 실제로는 등록된 것 → UPD로 다시 보낸다.
        boolean update = saved.getRegisteredAt() != null;
        String code;
        String msg;
        try {
            InicisPayoutClient.Result result = payoutClient.upsertSubMall(saved, update);
            if (!update && "EM04".equals(result.getCode())) {
                result = payoutClient.upsertSubMall(saved, true);
            }
            code = result.getCode();
            msg = result.getMsg();
        } catch (InicisPayoutClient.UncertainResultException e) {
            code = null;
            msg = "이니시스 응답 확인 불가 — 다시 저장해주세요 (" + e.getMessage() + ")";
        }

        boolean ok = code != null && InicisPayoutClient.UPSERT_SUCCESS.contains(code);
        String finalCode = code;
        String finalMsg = msg;
        TeamPayoutAccount result = inNewTransaction(status -> {
            TeamPayoutAccount account = accountRepository.findById(saved.getId()).orElseThrow();
            account.setStatus(ok ? TeamPayoutAccount.RegisterStatus.REGISTERED
                    : (finalCode == null ? TeamPayoutAccount.RegisterStatus.NOT_REGISTERED : TeamPayoutAccount.RegisterStatus.FAILED));
            account.setResultCode(finalCode);
            account.setResultMsg(finalMsg);
            if (ok && account.getRegisteredAt() == null) account.setRegisteredAt(LocalDateTime.now());
            return accountRepository.save(account);
        });
        log.info("[Payout] 서브몰 {} — team={}, mallId={}, code={}, msg={}",
                update ? "수정" : "등록", teamUid, result.getMallId(), finalCode, finalMsg);
        return getPayoutAccount(teamUid);
    }

    // ─────────────────────────────────────────────
    // 팀 운영자 본인 등록 (앱 팀 설정 > 지급 계좌)
    // ─────────────────────────────────────────────

    /** 팀 운영자가 앱에서 보는 지급 계좌. 운영자 본인만 조회 가능. */
    public SettlementDto.PayoutAccountResponse getOwnerPayoutAccount(String teamUid, String userUid) {
        requireOwner(teamUid, userUid);
        SettlementDto.PayoutAccountResponse res = getPayoutAccount(teamUid);
        res.setOwnerName(userRepository.findByUid(userUid).map(User::getActualName).map(SettlementPayoutService::trim).orElse(null));
        return res;
    }

    /**
     * 팀 운영자가 지급 계좌를 등록한다 (이니시스 서브몰 등록까지 즉시).
     * - 대표자 = 운영자 본인(프로필 실명, 없으면 예금주). 예금주는 운영자와 달라도 된다(2026-11-20 결정) —
     *   앱이 다르면 확인 창을 띄운다. 다른 명의는 이니시스 AML 심사에서 고객확인 대상이 될 수 있다.
     * - 상호명은 팀명, 사업자번호는 없음(개인).
     * - 저장한 계좌는 팀의 환불 계좌(Team.refundBank*)에도 그대로 반영한다 — 팀 삭제 환불 등 기존 화면이 같은 계좌를 보게.
     */
    public SettlementDto.PayoutAccountResponse saveOwnerPayoutAccount(String teamUid, String userUid,
                                                                      SettlementDto.PayoutAccountRequest req) {
        Team team = requireOwner(teamUid, userUid);
        User owner = userRepository.findByUid(userUid)
                .orElseThrow(() -> new IllegalArgumentException("사용자 정보를 찾을 수 없습니다."));
        if (!payoutClient.isConfigured()) {
            throw new IllegalStateException("지금은 지급 계좌를 등록할 수 없습니다. 고객센터로 문의해주세요.");
        }

        String holder = trim(req.getAccountHolder());
        String realName = trim(owner.getActualName());
        String boss = realName != null ? realName : holder;
        if (holder != null && boss != null && !boss.replaceAll("\\s", "").equals(holder.replaceAll("\\s", ""))) {
            log.info("[Payout] 운영자와 다른 예금주로 지급 계좌 등록 — team={}, owner={}", teamUid, userUid);
        }

        SettlementDto.PayoutAccountRequest ownerReq = SettlementDto.PayoutAccountRequest.builder()
                .companyName(team.getName())
                .businessNo(null)
                .bossName(boss)
                .accountHolder(holder)
                .bankCode(req.getBankCode())
                .accountNo(req.getAccountNo())
                .phone(req.getPhone())
                .email(req.getEmail())
                .birthDate(req.getBirthDate())
                .build();
        SettlementDto.PayoutAccountResponse res = savePayoutAccount(teamUid, ownerReq);

        // 팀 환불 계좌도 같은 계좌로 맞춘다
        inNewTransaction(status -> {
            Team t = teamRepository.findByUid(teamUid).orElseThrow();
            t.setRefundBankName(BANKS.getOrDefault(res.getBankCode(), res.getBankCode()));
            t.setRefundBankAccount(res.getAccountNo());
            return teamRepository.save(t);
        });
        res.setTeamRefundBankName(BANKS.getOrDefault(res.getBankCode(), res.getBankCode()));
        res.setTeamRefundBankAccount(res.getAccountNo());
        res.setOwnerName(realName);
        return res;
    }

    private Team requireOwner(String teamUid, String userUid) {
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));
        if (userUid == null || !userUid.equals(team.getOwnerUid())) {
            throw new IllegalArgumentException("팀 운영자만 지급 계좌를 관리할 수 있습니다.");
        }
        return team;
    }

    public Map<String, Object> getAmlStatus(String teamUid) {
        requireConfigured();
        TeamPayoutAccount account = accountRepository.findByTeamUid(teamUid)
                .filter(a -> a.getMallId() != null)
                .orElseThrow(() -> new IllegalArgumentException("이니시스에 등록된 지급 계좌가 없습니다."));
        InicisPayoutClient.Result result = payoutClient.getAmlStatus(account.getMallId());
        Map<String, Object> res = new java.util.LinkedHashMap<>(result.dataMap());
        res.put("code", result.getCode());
        res.put("msg", result.getMsg());
        return res;
    }

    // ─────────────────────────────────────────────
    // 지급 요청
    // ─────────────────────────────────────────────

    /**
     * 정산서 1건을 이니시스 지급대행으로 지급 요청한다.
     * @param payoutDate yyyy-MM-dd (null이면 다음 평일). 익일지급 차수라 오늘 이후 평일만 허용.
     */
    public SettlementDto.HistoryResponse requestPayout(String settlementUid, String payoutDate, String adminNote) {
        requireConfigured();
        String dtPay = resolvePayoutDate(payoutDate);
        checkPreviousAttempt(settlementUid);
        checkBalance(settlementUid);

        // 1) 검증 + REQUESTING 커밋 (API 호출 전)
        Settlement requesting = inNewTransaction(status -> {
            Settlement s = settlementRepository.findById(settlementUid)
                    .orElseThrow(() -> new IllegalArgumentException("정산 내역을 찾을 수 없습니다."));
            if (!PAYABLE.contains(s.getStatus())) {
                throw new IllegalArgumentException("지급 요청할 수 없는 상태입니다: " + s.getStatus());
            }
            if (s.getStatus() == SettlementStatus.FAILED && dtPay.equals(s.getPayoutDate())) {
                // 같은 (서브몰, 지급일, 금액) 조합이 송금결과에 두 번 생기면 어느 요청의 결과인지 구분할 수 없다
                throw new IllegalArgumentException("실패한 요청과 다른 지급일을 선택해주세요.");
            }
            boolean otherInFlight = settlementRepository.findByTeamUidAndStatusIn(s.getTeamUid(), IN_FLIGHT).stream()
                    .anyMatch(o -> !o.getUid().equals(s.getUid()));
            if (otherInFlight) {
                throw new IllegalArgumentException("이 팀의 다른 정산 지급이 진행 중입니다. 완료 후 요청해주세요.");
            }
            verifyAmount(s);

            TeamPayoutAccount account = accountRepository.findByTeamUid(s.getTeamUid())
                    .filter(a -> a.getStatus() == TeamPayoutAccount.RegisterStatus.REGISTERED)
                    .orElseThrow(() -> new IllegalArgumentException("이니시스에 등록된 지급 계좌가 없습니다. 지급 계좌를 먼저 등록해주세요."));

            if (settlementRepository.transitionStatus(s.getUid(), PAYABLE, SettlementStatus.REQUESTING) != 1) {
                throw new IllegalArgumentException("다른 요청이 먼저 처리 중입니다. 새로고침 후 확인해주세요.");
            }
            Settlement fresh = settlementRepository.findById(settlementUid).orElseThrow();
            fresh.setPayoutMallId(account.getMallId());
            fresh.setPayoutBankCode(account.getBankCode());
            fresh.setPayoutAccountNo(account.getAccountNo());
            fresh.setPayoutAccountHolder(account.getAccountHolder());
            fresh.setPayoutDate(dtPay);
            fresh.setPayoutRequestId(payoutClient.newRequestId());
            fresh.setPayoutRequestedAt(LocalDateTime.now());
            fresh.setPayoutResultCode(null);
            fresh.setPayoutResultMsg("이니시스 응답 대기 중");
            if (adminNote != null && !adminNote.isBlank()) fresh.setAdminNote(adminNote);
            return settlementRepository.save(fresh);
        });

        // 2) 이니시스 호출 (트랜잭션 밖)
        log.info("[Payout] 지급 요청 — uid={}, team={}, mallId={}, dtPay={}, amount={}, requestId={}",
                requesting.getUid(), requesting.getTeamName(), requesting.getPayoutMallId(), dtPay,
                requesting.getTotalAmount(), requesting.getPayoutRequestId());
        InicisPayoutClient.Result result;
        try {
            result = payoutClient.requestPayout(requesting.getPayoutMallId(), dtPay,
                    requesting.getTotalAmount(), requesting.getPayoutRequestId());
        } catch (InicisPayoutClient.UncertainResultException e) {
            // REQUESTING 유지 — 접수됐는지 모르므로 재요청 금지. 송금결과 조회로 확인한다.
            return updateResult(settlementUid, requesting.getPayoutRequestId(), SettlementStatus.REQUESTING, null,
                    "응답 확인 불가(" + e.getMessage() + ") — 재요청하지 말고 송금결과 조회로 확인하세요");
        } catch (RuntimeException e) {
            // 요청을 보내기 전 단계 오류(설정 누락 등)라도 보냈는지 확신할 수 없으면 REQUESTING 유지가 안전하다
            log.error("[Payout] 지급 요청 중 예외 — uid={}", settlementUid, e);
            return updateResult(settlementUid, requesting.getPayoutRequestId(), SettlementStatus.REQUESTING, null,
                    "요청 중 오류(" + e.getMessage() + ") — 송금결과 조회로 확인하세요");
        }

        // 3) 결과 반영
        boolean accepted = result.isCode(InicisPayoutClient.PAYREQ_SUCCESS);
        return updateResult(settlementUid, requesting.getPayoutRequestId(), accepted ? SettlementStatus.REQUESTED : SettlementStatus.FAILED,
                result.getCode(), result.getMsg());
    }

    /** 지급 요청 취소 — 이니시스 접수(REQUESTED) 후 지급일 전까지만 */
    public SettlementDto.HistoryResponse cancelPayout(String settlementUid) {
        requireConfigured();
        Settlement s = settlementRepository.findById(settlementUid)
                .orElseThrow(() -> new IllegalArgumentException("정산 내역을 찾을 수 없습니다."));
        if (s.getStatus() != SettlementStatus.REQUESTED) {
            throw new IllegalArgumentException("이니시스에 접수된 지급만 취소할 수 있습니다.");
        }
        if (!LocalDate.parse(s.getPayoutDate(), YMD).isAfter(today())) {
            throw new IllegalArgumentException("지급일 당일/이후에는 취소할 수 없습니다.");
        }

        InicisPayoutClient.Result result = payoutClient.deletePayout(s.getPayoutMallId(), s.getPayoutDate(), s.getTotalAmount());
        if (!InicisPayoutClient.PAYREQ_DELETE_SUCCESS.equals(result.getCode())) {
            throw new IllegalArgumentException("이니시스 지급 취소 실패: [" + result.getCode() + "] " + result.getMsg());
        }
        return inNewTransaction(status -> {
            if (settlementRepository.transitionStatus(settlementUid,
                    Collections.singletonList(SettlementStatus.REQUESTED), SettlementStatus.PENDING) != 1) {
                throw new IllegalStateException("상태가 바뀌어 취소 반영에 실패했습니다. 이니시스에서는 취소됨 — 확인 필요");
            }
            Settlement fresh = settlementRepository.findById(settlementUid).orElseThrow();
            fresh.setPayoutResultCode(result.getCode());
            fresh.setPayoutResultMsg("지급 요청 취소됨 (" + fresh.getPayoutDate() + ")");
            fresh.setPayoutDate(null);
            return SettlementDto.HistoryResponse.from(settlementRepository.save(fresh));
        });
    }

    /**
     * 응답 불명(REQUESTING) 건을 FAILED로 돌려 재요청할 수 있게 한다.
     *
     * "송금결과에 안 보인다"만으로는 판단하지 않는다 — 지급일 전에는 접수된 건도 송금결과에 없을 수 있어서,
     * 그걸 믿고 재요청하면 **두 번 지급된다.** 그래서:
     *  1. 지급일 전이면 같은 (서브몰, 지급일, 금액)으로 삭제(DEL)를 보낸다 → SB03(삭제 성공)이면 접수돼 있던 걸 지운 것이므로 안전.
     *  2. 지급일이 지났으면 송금결과에 있는지 본다 → 있으면 거부(동기화가 처리).
     *  3. 그 외(삭제 실패 등 판단 불가)는 관리자가 이니시스(1588-4954)에 미접수를 직접 확인하고 force=true로 요청해야 한다.
     *
     * 접수(REQUESTED)됐지만 지급일이 와도 송금되지 않은 건(잔액 부족 등)도 여기서 FAILED로 돌린다.
     * 이니시스는 잔액 부족을 송금결과에 남기지 않아(SC02) 자동 판단이 불가능하므로 항상 force — 관리자가 이니시스에
     * "이 건은 송금되지 않고 종료됐다(나중에 재시도 안 함)"를 확인한 경우에만.
     */
    public SettlementDto.HistoryResponse markRequestFailed(String settlementUid, String adminNote, boolean force) {
        requireConfigured();
        Settlement s = settlementRepository.findById(settlementUid)
                .orElseThrow(() -> new IllegalArgumentException("정산 내역을 찾을 수 없습니다."));
        if (s.getStatus() == SettlementStatus.REQUESTED) {
            return markUnremitted(s, adminNote, force);
        }
        if (s.getStatus() != SettlementStatus.REQUESTING) {
            throw new IllegalArgumentException("응답 확인 불가 또는 미송금 상태의 정산만 처리할 수 있습니다.");
        }
        // 요청 직후엔 이니시스 호출이 아직 진행 중일 수 있다 — 그 사이 DEL·실패 처리 후 원 요청이 접수되면 재요청 시 이중 지급(2026-12-01)
        if (s.getPayoutRequestedAt() != null && s.getPayoutRequestedAt().isAfter(LocalDateTime.now().minusMinutes(3))) {
            throw new IllegalArgumentException("지급 요청 직후라 이니시스 응답을 기다리는 중입니다. 3분 뒤 다시 확인해주세요.");
        }

        String reason;
        if (s.getPayoutDate() != null && s.getPayoutDate().compareTo(today().format(YMD)) > 0) {
            InicisPayoutClient.Result del = payoutClient.deletePayout(s.getPayoutMallId(), s.getPayoutDate(), s.getTotalAmount());
            if (InicisPayoutClient.PAYREQ_DELETE_SUCCESS.equals(del.getCode())) {
                reason = "접수돼 있던 요청을 이니시스에서 삭제함(SB03)";
            } else if (force) {
                reason = "관리자가 이니시스 미접수 확인(삭제 응답 [" + del.getCode() + "] " + del.getMsg() + ")";
            } else {
                throw new IllegalArgumentException("이니시스 삭제 응답 [" + del.getCode() + "] " + del.getMsg()
                        + " — 접수 여부를 판단할 수 없습니다. 이니시스에 미접수를 확인한 뒤 '강제 실패 처리'를 해주세요.");
            }
        } else if (s.getPayoutDate() != null && s.getPayoutDate().equals(today().format(YMD))) {
            // 당일엔 DEL도 안 되고(지급일 당일 취소 불가) 송금결과도 아직 안 나왔을 수 있다 — markUnremitted와 같은 이유
            throw new IllegalArgumentException("지급일 당일에는 송금이 진행 중일 수 있습니다 — 내일 송금결과를 확인한 뒤 처리해주세요.");
        } else {
            InicisPayoutClient.Result result = payoutClient.getPayoutResults(s.getPayoutDate(), s.getPayoutDate());
            if (findRemitRow(result.dataList(), s).isPresent()) {
                throw new IllegalArgumentException("이니시스 송금결과에 이 지급 건이 있습니다 — 송금결과 동기화를 실행해주세요.");
            }
            if (!force) {
                throw new IllegalArgumentException("지급일이 지나 삭제로 확인할 수 없습니다. 이니시스에 미접수를 확인한 뒤 '강제 실패 처리'를 해주세요.");
            }
            reason = "관리자가 이니시스 미접수 확인(송금결과 없음)";
        }

        String finalReason = reason;
        return inNewTransaction(status -> {
            if (settlementRepository.transitionStatus(settlementUid,
                    Collections.singletonList(SettlementStatus.REQUESTING), SettlementStatus.FAILED) != 1) {
                throw new IllegalArgumentException("상태가 바뀌었습니다. 새로고침 후 확인해주세요.");
            }
            Settlement fresh = settlementRepository.findById(settlementUid).orElseThrow();
            fresh.setPayoutResultMsg(finalReason + (adminNote != null && !adminNote.isBlank() ? " — " + adminNote : ""));
            log.warn("[Payout] 응답 불명 건 실패 처리 — uid={}, force={}, reason={}", settlementUid, force, finalReason);
            return SettlementDto.HistoryResponse.from(settlementRepository.save(fresh));
        });
    }

    /**
     * 지급 요청 전 잔액 확인 — 이니시스는 잔액이 모자라도 지급 요청을 SB01로 받아 두고, 지급일에 송금만 안 한다(결과도 안 남김).
     * 잔액이 조회되고(SD01) 지급액보다 작을 때만 막는다. 조회 실패·SD02(내역 없음)는 판단 근거가 아니라 통과시킨다.
     * 같은 지급일에 여러 팀을 요청하면 합계는 따로 확인하지 않는다(요청 시점 잔액 기준).
     */
    private void checkBalance(String settlementUid) {
        Settlement s = settlementRepository.findById(settlementUid)
                .orElseThrow(() -> new IllegalArgumentException("정산 내역을 찾을 수 없습니다."));
        Map<String, Object> balance;
        try {
            balance = getBalance();
        } catch (RuntimeException e) {
            log.warn("[Payout] 지급 전 잔액 조회 실패 — 확인 없이 진행: {}", e.getMessage());
            return;
        }
        if (!"SD01".equals(balance.get("code")) || balance.get("totalAmt") == null) return;
        long amount;
        try {
            amount = Long.parseLong(str(balance.get("totalAmt")).replace(",", ""));
        } catch (NumberFormatException e) {
            return;
        }
        if (amount < s.getTotalAmount()) {
            throw new IllegalArgumentException("이니시스 지급대행 잔액이 부족합니다 (잔액 " + String.format("%,d원", amount)
                    + " < 지급액 " + won(s.getTotalAmount()) + "). 잔액을 채운 뒤 요청해주세요.");
        }
    }

    /**
     * FAILED 재요청 직전 — 이전 요청(지급일이 이미 온 것)이 실제로는 송금됐는지 한 번 더 본다.
     * 미송금 처리(force) 뒤 이니시스가 뒤늦게 송금했거나, 관리자가 잘못 판단한 경우의 이중 지급을 막는다.
     * 재요청하면 payoutDate가 새 날짜로 덮여 이전 요청은 더 이상 동기화로 추적되지 않으므로 여기가 마지막 확인 지점이다.
     * 조회가 실패하면 판단할 수 없으므로 막는다.
     */
    public void checkPreviousAttempt(String settlementUid) {
        Settlement s = settlementRepository.findById(settlementUid)
                .orElseThrow(() -> new IllegalArgumentException("정산 내역을 찾을 수 없습니다."));
        if (s.getStatus() == SettlementStatus.FAILED && s.getPayoutResultMsg() != null
                && s.getPayoutResultMsg().startsWith(LATE_ACCEPTED_MSG_PREFIX)) {
            // updateResult가 남긴 표시 — 실패 처리 뒤에 이전 요청이 이니시스에 접수됐다. 재요청·수동 이체 모두 이중 지급 위험.
            throw new IllegalArgumentException("이전 지급 요청이 실패 처리 뒤 이니시스에 접수됐습니다. 이니시스(1588-4954)에서 그 요청의 삭제·송금 여부를 "
                    + "확인하기 전에는 재요청이나 수동 이체를 하지 마세요. 확인 후에는 정산서를 취소하고 다시 생성해 처리합니다.");
        }
        checkNotRemitted(s);
    }

    /**
     * FAILED 정산서의 이전 요청(지급일이 온 것)이 실제로는 송금됐으면 막는다. 재요청·수동 완료·**정산서 취소**가 같이 쓴다 —
     * 취소하면 원장이 풀려 다음 정산서로 같은 돈이 또 나가므로 취소도 재요청과 같은 위험이다(2026-12-03).
     */
    public void checkNotRemitted(Settlement s) {
        if (!payoutClient.isConfigured()) return;
        if (s.getStatus() != SettlementStatus.FAILED || s.getPayoutDate() == null || s.getPayoutMallId() == null) return;
        String todayYmd = today().format(YMD);
        if (s.getPayoutDate().compareTo(todayYmd) > 0) return; // 지급일 전 실패(거절·삭제 확인) — 송금됐을 수 없음
        InicisPayoutClient.Result result;
        try {
            result = payoutClient.getPayoutResults(s.getPayoutDate(), todayYmd);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("이전 지급 요청의 송금 여부를 확인하지 못했습니다(" + e.getMessage() + "). 잠시 후 다시 시도해주세요.");
        }
        if (!"SC01".equals(result.getCode()) && !"SC02".equals(result.getCode())) {
            throw new IllegalArgumentException("이전 지급 요청의 송금 여부를 확인하지 못했습니다: [" + result.getCode() + "] " + result.getMsg());
        }
        Optional<Map<String, Object>> row = findRemitRow(result.dataList(), s);
        if (row.isPresent() && InicisPayoutClient.REMIT_SUCCESS.equals(str(row.get().get("clPay")))) {
            log.error("[Payout] 재요청 차단 — 이전 요청이 송금됨. uid={}, dtPay={}", s.getUid(), s.getPayoutDate());
            throw new IllegalArgumentException("이전 지급 요청(지급일 " + s.getPayoutDate() + ")이 이니시스에서 송금 완료됐습니다. "
                    + "재요청하면 이중 지급됩니다 — 이니시스(1588-4954)와 확인 후 처리해주세요.");
        }
    }

    /** REQUESTED인데 지급일이 와도 송금되지 않은 건 → FAILED (재요청 가능) */
    private SettlementDto.HistoryResponse markUnremitted(Settlement s, String adminNote, boolean force) {
        String todayYmd = today().format(YMD);
        if (s.getPayoutDate() == null || s.getPayoutDate().compareTo(todayYmd) > 0) {
            throw new IllegalArgumentException("아직 지급일 전입니다 — '지급 취소'를 사용해주세요.");
        }
        // 지급일 당일은 아직 송금 중일 수 있다 — 오전에 결과가 없다고 FAILED로 돌리고 다른 날로 재요청하면,
        // 오후에 원 요청이 송금돼도 재요청 시점의 checkPreviousAttempt엔 안 보여 이중 지급된다(2026-12-01).
        if (s.getPayoutDate().equals(todayYmd)) {
            throw new IllegalArgumentException("지급일 당일에는 송금이 진행 중일 수 있습니다 — 내일 송금결과를 확인한 뒤 처리해주세요.");
        }
        InicisPayoutClient.Result result = payoutClient.getPayoutResults(s.getPayoutDate(), todayYmd);
        if (!"SC01".equals(result.getCode()) && !"SC02".equals(result.getCode())) {
            throw new IllegalArgumentException("이니시스 송금결과 조회 실패: [" + result.getCode() + "] " + result.getMsg());
        }
        if (findRemitRow(result.dataList(), s).isPresent()) {
            throw new IllegalArgumentException("이니시스 송금결과에 이 지급 건이 있습니다 — 송금결과 동기화를 실행해주세요.");
        }
        if (!force) {
            throw new IllegalArgumentException("송금결과가 없습니다(잔액 부족 등). 이니시스에 이 건이 송금되지 않고 종료됐음을 확인한 뒤 '강제 실패 처리'를 해주세요.");
        }
        String reason = "미송금 — 관리자가 이니시스에 송금 종료 확인(지급일 " + s.getPayoutDate() + ", 송금결과 없음)";
        return inNewTransaction(status -> {
            if (settlementRepository.transitionStatus(s.getUid(),
                    Collections.singletonList(SettlementStatus.REQUESTED), SettlementStatus.FAILED) != 1) {
                throw new IllegalArgumentException("상태가 바뀌었습니다. 새로고침 후 확인해주세요.");
            }
            Settlement fresh = settlementRepository.findById(s.getUid()).orElseThrow();
            fresh.setPayoutResultMsg(reason + (adminNote != null && !adminNote.isBlank() ? " — " + adminNote : ""));
            log.warn("[Payout] 미송금 건 실패 처리 — uid={}, dtPay={}", s.getUid(), s.getPayoutDate());
            return SettlementDto.HistoryResponse.from(settlementRepository.save(fresh));
        });
    }

    // ─────────────────────────────────────────────
    // 송금결과 동기화
    // ─────────────────────────────────────────────

    /** 매일 9·12·15·18시에 송금결과를 확인해 COMPLETED/FAILED로 반영 */
    @Scheduled(cron = "0 0 9,12,15,18 * * ?", zone = "Asia/Seoul")
    public void scheduledSync() {
        if (!payoutClient.isConfigured()) return;
        try {
            SettlementDto.SyncResult r = syncPayoutResults();
            if (r.getChecked() > 0) log.info("[Payout] 송금결과 동기화 — {}", r);
        } catch (Exception e) {
            log.error("[Payout] 송금결과 동기화 실패 — {}", e.getMessage());
        }
    }

    /**
     * 지급일이 지난 REQUESTED/REQUESTING 건을 이니시스 송금결과와 대조한다.
     * 매칭 키: 서브몰(idMall) + 지급일(dtPay) + 금액(amtSupply). 같은 팀은 지급이 동시에 하나만 진행되도록 막아 두었으므로 키가 겹치지 않는다.
     */
    public SettlementDto.SyncResult syncPayoutResults() {
        requireConfigured();
        String todayYmd = today().format(YMD);
        List<Settlement> targets = new java.util.ArrayList<>(settlementRepository.findByStatusIn(IN_FLIGHT));
        targets.removeIf(s -> s.getPayoutDate() == null || s.getPayoutDate().compareTo(todayYmd) > 0);

        int completed = 0, failed = 0, waiting = 0, overdue = 0;
        if (targets.isEmpty()) {
            return SettlementDto.SyncResult.builder().checked(0).completed(0).failed(0).waiting(0).overdue(0).build();
        }
        String start = targets.stream().map(Settlement::getPayoutDate).min(String::compareTo).get();
        InicisPayoutClient.Result result = payoutClient.getPayoutResults(start, todayYmd);
        if (!"SC01".equals(result.getCode()) && !"SC02".equals(result.getCode())) {
            throw new IllegalStateException("이니시스 송금결과 조회 실패: [" + result.getCode() + "] " + result.getMsg());
        }
        List<Map<String, Object>> rows = result.dataList();

        for (Settlement s : targets) {
            Optional<Map<String, Object>> row = findRemitRow(rows, s);
            String clPay = row.map(r -> str(r.get("clPay"))).orElse("");
            if (clPay.isEmpty()) {
                waiting++;
                // 지급일이 지났는데 결과가 없으면 잔액 부족 등으로 송금되지 않은 것 — 이니시스는 이걸 결과로 남기지 않는다.
                // 이중 지급 위험 때문에 자동 FAILED는 하지 않고 관리자가 볼 수 있게 표시만 한다.
                if (s.getStatus() == SettlementStatus.REQUESTED && s.getPayoutDate().compareTo(todayYmd) < 0) {
                    overdue++;
                    if (!UNREMITTED_MSG.equals(s.getPayoutResultMsg())) {
                        log.warn("[Payout] 지급일 지났는데 송금결과 없음 — uid={}, team={}, dtPay={}",
                                s.getUid(), s.getTeamName(), s.getPayoutDate());
                        inNewTransaction(st -> settlementRepository.updateResultMsgIfStatus(
                                s.getUid(), SettlementStatus.REQUESTED, UNREMITTED_MSG));
                    }
                }
                continue;
            }
            boolean success = InicisPayoutClient.REMIT_SUCCESS.equals(clPay);
            String remitDate = str(row.get().get("remitDtPay"));
            Settlement updated = inNewTransaction(status -> {
                if (settlementRepository.transitionStatus(s.getUid(), IN_FLIGHT,
                        success ? SettlementStatus.COMPLETED : SettlementStatus.FAILED) != 1) {
                    return null;
                }
                Settlement fresh = settlementRepository.findById(s.getUid()).orElseThrow();
                fresh.setPayoutResultCode(clPay);
                if (success) {
                    fresh.setPayoutMethod("INICIS");
                    fresh.setSettledAt(LocalDateTime.now());
                    fresh.setPayoutResultMsg("송금 완료 (송금일 " + remitDate + ")");
                    recordPayout(fresh);
                } else {
                    fresh.setPayoutResultMsg("송금 실패 (결과코드 " + clPay + ", " + remitDate + ") — 다른 지급일로 재요청 필요");
                }
                return settlementRepository.save(fresh);
            });
            if (updated == null) continue;
            if (success) {
                completed++;
                notifyCompleted(updated);
            } else {
                failed++;
                log.warn("[Payout] 송금 실패 — uid={}, team={}, clPay={}", s.getUid(), s.getTeamName(), clPay);
            }
        }
        return SettlementDto.SyncResult.builder()
                .checked(targets.size()).completed(completed).failed(failed).waiting(waiting).overdue(overdue).build();
    }

    /** 지급대행 잔액 — 이니시스가 서브몰에 지급할 수 있는 재원 */
    public Map<String, Object> getBalance() {
        requireConfigured();
        String ymd = today().format(YMD);
        InicisPayoutClient.Result result = payoutClient.getBalance(ymd, ymd);
        Map<String, Object> res = new java.util.LinkedHashMap<>(result.dataMap());
        res.put("code", result.getCode());
        res.put("msg", result.getMsg());
        return res;
    }

    // ─────────────────────────────────────────────
    // 공용
    // ─────────────────────────────────────────────

    public boolean isConfigured() {
        return payoutClient.isConfigured();
    }

    public void notifyCompleted(Settlement s) {
        if (s.getOwnerUid() == null) return;
        notificationService.createNotification(
                s.getOwnerUid(),
                Notification.NotificationType.SYSTEM,
                "정산이 완료되었습니다",
                s.getTeamName() + " 팀의 " + s.getPeriod() + " 정산이 완료되었습니다. "
                        + "지급액: " + describeAmount(s),
                s.getUid(),
                "SETTLEMENT",
                "/mypage");
    }

    /**
     * 팀 운영자 캐시 사용내역에 정산금 지급을 기록(잔액 무관). COMPLETED로 바꾸는 트랜잭션 안에서 호출해야 한다.
     * 운영자가 없으면(팀 운영자 미지정) 기록할 사용자가 없어 건너뛴다 — 정산 이력에는 남아 있다.
     */
    public void recordPayout(Settlement s) {
        if (s.getOwnerUid() == null) {
            log.warn("[Payout] 팀 운영자가 없어 캐시 내역 기록 생략 — uid={}, team={}", s.getUid(), s.getTeamName());
            return;
        }
        String via = "INICIS".equals(s.getPayoutMethod()) ? "이니시스 지급대행" : "계좌이체";
        cashService.recordSettlementPayout(s.getOwnerUid(), s.getTotalAmount(),
                "팀 정산금 지급 (" + s.getTeamName() + " · " + s.getPeriod() + " · " + via + " · " + describeAmount(s) + ")",
                s.getUid(), s.getPayoutRequestId());
    }

    /**
     * 원장 합계 = 정산서 총액, 실지급액 = 총액 − 수수료 − 송금 수수료 > 0 인지 확인.
     * 하나라도 어긋나면 정산서가 손상된 것이므로 절대 지급하지 않는다.
     */
    public void verifyAmount(Settlement s) {
        Object[] sum = settlementRepository.sumItemsRaw(s.getUid()).get(0);
        long ledgerTotal = ((Number) sum[0]).longValue();
        long rows = ((Number) sum[2]).longValue();
        if (rows == 0) {
            throw new IllegalStateException("정산서에 담긴 결제 건이 없습니다(원장 없음). 정산서를 취소 후 다시 생성해주세요.");
        }
        if (ledgerTotal != s.ledgerAmount()) {
            log.error("[Payout] 금액 불일치 — uid={}, 정산서 총액={}, 원장={}", s.getUid(), s.ledgerAmount(), ledgerTotal);
            throw new IllegalStateException("정산서 총액(" + s.ledgerAmount() + ")과 원장 합계(" + ledgerTotal + ")가 다릅니다. 지급을 중단합니다.");
        }
        if (!s.isPayoutConsistent()) {
            log.error("[Payout] 수수료 계산 불일치 — uid={}, 총액={}, 수수료율={}, 수수료={}, 송금수수료={}, 실지급={}", s.getUid(),
                    s.getGrossAmount(), s.getFeeRate(), s.getFeeAmount(), s.getTransferFee(), s.getTotalAmount());
            throw new IllegalStateException("정산서의 수수료·실지급액 계산이 맞지 않습니다. 지급을 중단합니다.");
        }
        if (s.getTotalAmount() <= 0) {
            throw new IllegalStateException("지급할 금액이 없습니다.");
        }
    }

    /** 알림·사용내역용 금액 설명 — "25,000원 − 수수료 800원 − 송금 수수료 500원 = 23,700원" */
    public static String describeAmount(Settlement s) {
        if (s.getGrossAmount() == null) return won(s.getTotalAmount());
        StringBuilder sb = new StringBuilder(won(s.getGrossAmount()));
        if (s.getFeeAmount() != null && s.getFeeAmount() > 0) {
            sb.append(" − 수수료 ").append(won(s.getFeeAmount()))
              .append("(").append(s.getFeeRate().stripTrailingZeros().toPlainString()).append("%)");
        }
        if (s.getTransferFee() != null && s.getTransferFee() > 0) {
            sb.append(" − 송금 수수료 ").append(won(s.getTransferFee()));
        }
        return sb.append(" = ").append(won(s.getTotalAmount())).toString();
    }

    private static String won(int amount) {
        return String.format("%,d원", amount);
    }

    /** 다음 평일 (공휴일은 모름 — 공휴일이면 이니시스가 EM13/EM14로 거절 → FAILED, 다른 날로 재요청) */
    public LocalDate nextBusinessDay() {
        LocalDate d = today().plusDays(1);
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) d = d.plusDays(1);
        return d;
    }

    private String resolvePayoutDate(String payoutDate) {
        if (payoutDate == null || payoutDate.isBlank()) return nextBusinessDay().format(YMD);
        LocalDate d;
        try {
            d = LocalDate.parse(payoutDate.replace("-", ""), YMD);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("지급일 형식이 올바르지 않습니다 (yyyy-MM-dd).");
        }
        if (!d.isAfter(today())) {
            throw new IllegalArgumentException("지급일은 내일 이후여야 합니다 (익일지급).");
        }
        if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            throw new IllegalArgumentException("지급일은 영업일(평일)이어야 합니다.");
        }
        return d.format(YMD);
    }

    private Optional<Map<String, Object>> findRemitRow(List<Map<String, Object>> rows, Settlement s) {
        return rows.stream()
                .filter(r -> s.getPayoutMallId() != null && s.getPayoutMallId().equals(str(r.get("idMall"))))
                .filter(r -> s.getPayoutDate() != null && s.getPayoutDate().equals(str(r.get("dtPay"))))
                .filter(r -> amountEquals(r.get("amtSupply"), s.getTotalAmount()))
                .filter(r -> str(r.get("svcType")).isEmpty() || "REQ".equalsIgnoreCase(str(r.get("svcType"))))
                // 같은 키로 성공 행이 있으면 그걸 우선
                .sorted((a, b) -> Boolean.compare(
                        InicisPayoutClient.REMIT_SUCCESS.equals(str(b.get("clPay"))),
                        InicisPayoutClient.REMIT_SUCCESS.equals(str(a.get("clPay")))))
                .findFirst();
    }

    private static boolean amountEquals(Object value, Integer expected) {
        if (value == null || expected == null) return false;
        try {
            return new java.math.BigDecimal(String.valueOf(value).trim()).compareTo(java.math.BigDecimal.valueOf(expected)) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * 지급 요청 응답 반영 — **그 요청(requestId)이 아직 REQUESTING일 때만** 조건부 UPDATE로 바꾼다(2026-12-01).
     * 예전엔 일반 조회 후 엔티티 save라, open-in-view로 1단계에서 읽어 둔 옛 객체(REQUESTING)를 보고 그 사이 관리자가 바꾼
     * FAILED(미접수 처리)나 그 뒤의 재요청 상태를 이 응답으로 덮어쓸 수 있었다.
     */
    private SettlementDto.HistoryResponse updateResult(String uid, String requestId, SettlementStatus to, String code, String msg) {
        return inNewTransaction(status -> {
            if (settlementRepository.transitionIfRequest(uid, requestId, SettlementStatus.REQUESTING, to) != 1) {
                Settlement s = settlementRepository.findById(uid).orElseThrow();
                boolean accepted = code != null && InicisPayoutClient.PAYREQ_SUCCESS.contains(code);
                if (accepted) {
                    // 관리자가 응답 전에 실패(미접수) 처리했는데 이니시스는 접수했다 — 재요청하면 이중 지급
                    log.error("[Payout] ⚠️ 실패 처리된 정산의 지급 요청이 이니시스에 접수됨 — 재요청 금지, 이니시스에서 삭제 확인 필요. "
                            + "uid={}, requestId={}, 현재 상태={}, code={}", uid, requestId, s.getStatus(), code);
                    settlementRepository.updateResultMsgIfStatus(uid, SettlementStatus.FAILED,
                            LATE_ACCEPTED_MSG_PREFIX + " 이전 지급 요청(" + requestId + ")이 이니시스에 접수됨 — 재요청 전 이니시스(1588-4954)에서 삭제 확인 필요");
                } else {
                    log.warn("[Payout] 결과 반영 생략 — uid={}, 현재 상태={}, 받은 결과={} {}", uid, s.getStatus(), code, msg);
                }
                return SettlementDto.HistoryResponse.from(s);
            }
            Settlement s = settlementRepository.findById(uid).orElseThrow();
            s.setPayoutResultCode(code);
            s.setPayoutResultMsg(msg);
            log.info("[Payout] 지급 요청 결과 — uid={}, status={}, code={}, msg={}", uid, to, code, msg);
            return SettlementDto.HistoryResponse.from(settlementRepository.save(s));
        });
    }

    private TeamPayoutAccount validateAccount(SettlementDto.PayoutAccountRequest req) {
        String holder = trim(req.getAccountHolder());
        String boss = trim(req.getBossName());
        String bank = trim(req.getBankCode());
        String acct = digits(req.getAccountNo());
        String phone = digits(req.getPhone());
        String email = trim(req.getEmail());
        String birth = req.getBirthDate() != null ? req.getBirthDate().replace("-", "").trim() : null;
        String bizNo = digits(req.getBusinessNo());
        String company = trim(req.getCompanyName());

        require(boss, "대표자명");
        require(holder, "예금주명");
        require(bank, "은행");
        require(acct, "계좌번호");
        require(phone, "휴대전화번호");
        require(email, "이메일");
        require(birth, "생년월일");

        if (!BANK_CODES.contains(bank)) throw new IllegalArgumentException("지원하지 않는 은행코드입니다: " + bank);
        if (!HOLDER_PATTERN.matcher(holder).matches()) {
            throw new IllegalArgumentException("예금주명에 사용할 수 없는 문자가 있습니다 (한글/영문/숫자/공백/( ) & / - ' , . · 만 가능).");
        }
        if (!EMAIL.matcher(email).matches()) throw new IllegalArgumentException("이메일 형식이 올바르지 않습니다.");
        if (!DIGITS.matcher(birth).matches() || birth.length() != 8) {
            throw new IllegalArgumentException("생년월일은 8자리(yyyyMMdd)로 입력해주세요.");
        }
        try {
            LocalDate.parse(birth, YMD);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("생년월일이 올바른 날짜가 아닙니다.");
        }
        if (bizNo != null && bizNo.length() != 10) throw new IllegalArgumentException("사업자번호는 숫자 10자리입니다.");

        // 이니시스 전문 길이(byte) — UTF-8 기준으로 보수적으로 검사
        maxBytes(company, 50, "상호명");
        maxBytes(boss, 30, "대표자명");
        maxBytes(holder, 50, "예금주명");
        maxBytes(acct, 20, "계좌번호");
        maxBytes(phone, 20, "휴대전화번호");
        maxBytes(email, 60, "이메일");

        return TeamPayoutAccount.builder()
                .companyName(company).businessNo(bizNo).bossName(boss).accountHolder(holder)
                .bankCode(bank).accountNo(acct).phone(phone).email(email).birthDate(birth)
                .build();
    }

    private void requireConfigured() {
        if (!payoutClient.isConfigured()) {
            throw new IllegalStateException("이니시스 지급대행 API KEY(inicis.payout.api-key)가 서버에 설정되지 않았습니다.");
        }
    }

    private <T> T inNewTransaction(TransactionCallback<T> action) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return tx.execute(action);
    }

    private static LocalDate today() {
        return LocalDate.now(KST);
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static String trim(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    private static String digits(String s) {
        if (s == null) return null;
        String d = s.replaceAll("[^0-9]", "");
        return d.isEmpty() ? null : d;
    }

    private static void require(String value, String label) {
        if (value == null) throw new IllegalArgumentException(label + "을(를) 입력해주세요.");
    }

    private static void maxBytes(String value, int max, String label) {
        if (value != null && value.getBytes(StandardCharsets.UTF_8).length > max) {
            throw new IllegalArgumentException(label + "이(가) 너무 깁니다 (최대 " + max + "byte).");
        }
    }
}
