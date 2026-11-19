package com.ttwijang.cms.entity;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

import javax.persistence.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.GenericGenerator;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "settlement")
public class Settlement implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    private String uid;

    @Column(nullable = false)
    private String teamUid;

    private String teamName;

    private String ownerUid;

    private String bankName;

    private String bankAccount;

    /**
     * 팀에 실제로 보내는 금액(실지급액) = grossAmount − feeAmount − transferFee. 지급 요청·송금결과 대조·사용내역은 전부 이 값을 쓴다.
     * 수수료 도입(2026-11) 전 정산서는 gross/fee가 null이고 이 값이 곧 원장 합계다.
     */
    @Column(nullable = false)
    private Integer totalAmount;

    /** 원장(settlement_item) 합계 — 수수료 떼기 전 금액 */
    private Integer grossAmount;

    /** 정산서 생성 시점의 정산 수수료율(%) 스냅샷 — 이후 설정을 바꿔도 이 정산서는 그대로 */
    @Column(precision = 5, scale = 2)
    private BigDecimal feeRate;

    /** 수수료율로 뗀 금액 (원 단위 미만 버림) */
    private Integer feeAmount;

    /** 송금 수수료(원) — 정산서 생성 시점 설정값 스냅샷. 실지급액 = grossAmount − feeAmount − transferFee */
    private Integer transferFee;

    @Column(nullable = false)
    private Integer itemCount;

    @Column(nullable = false, length = 7)
    private String period; // "YYYY-MM"

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SettlementStatus status;

    private LocalDateTime settledAt;

    @Column(length = 500)
    private String adminNote;

    @CreationTimestamp
    private LocalDateTime createdDate;

    // ── 지급 정보 (이니시스 지급대행 / 수동 이체) ──────────────

    /** INICIS(지급대행 API) | MANUAL(관리자가 은행에서 직접 이체) — 완료 시점에 확정 */
    @Column(length = 10)
    private String payoutMethod;

    /** 지급 요청 당시 서브몰 정보 스냅샷 — 나중에 팀 계좌가 바뀌어도 어디로 보냈는지 남긴다 */
    @Column(length = 20)
    private String payoutMallId;

    @Column(length = 3)
    private String payoutBankCode;

    @Column(length = 20)
    private String payoutAccountNo;

    @Column(length = 50)
    private String payoutAccountHolder;

    /** 이니시스 dtPay(지급일자) yyyyMMdd */
    @Column(length = 8)
    private String payoutDate;

    /** 마지막 payreq의 X-Request-ID — 이니시스 문의 시 추적용 */
    @Column(length = 80)
    private String payoutRequestId;

    private LocalDateTime payoutRequestedAt;

    @Column(length = 10)
    private String payoutResultCode;

    private String payoutResultMsg;

    /**
     * PENDING ──지급요청──▶ REQUESTING ──이니시스 접수(SB01/SB05)──▶ REQUESTED ──송금성공(clPay=01)──▶ COMPLETED
     *    ▲                    │ 응답 불명(타임아웃 등): 그대로 머묾 → 송금결과 조회로 확인
     *    │                    └ 이니시스 거절(E***)──▶ FAILED ──재요청──▶ REQUESTING
     *    └──── 지급 취소(DEL, 지급일 전) ── REQUESTED
     * PENDING/FAILED ──수동 이체 완료──▶ COMPLETED
     *
     * ⚠️ REQUESTING은 "이니시스에 접수됐는지 모르는 상태"다. 여기서 재요청하면 이중 지급될 수 있으므로
     * 송금결과 조회로 확인하거나, 이니시스에서 미접수를 확인한 뒤에만 FAILED로 돌린다.
     */
    public enum SettlementStatus {
        PENDING, REQUESTING, REQUESTED, FAILED, COMPLETED
    }

    /**
     * 정산 수수료 = 원장 합계 × 수수료율(%), 원 단위 미만 버림. 정산서 합계에 한 번만 적용한다 —
     * 건별로 떼면 버림 오차가 건수만큼 쌓여 팀에 덜 가게 된다.
     */
    public static int feeOf(long grossAmount, BigDecimal feeRatePercent) {
        if (feeRatePercent == null || feeRatePercent.signum() == 0 || grossAmount <= 0) return 0;
        return BigDecimal.valueOf(grossAmount)
                .multiply(feeRatePercent)
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN)
                .intValueExact();
    }

    /** 수수료 도입 전 정산서는 grossAmount가 없으므로 totalAmount가 곧 원장 합계 */
    public int ledgerAmount() {
        return grossAmount != null ? grossAmount : totalAmount;
    }

    /** 실지급액이 원장 합계와 저장된 수수료로 다시 계산한 값과 같은지 — 수수료 도입 전 정산서는 원장 합계 그대로 */
    public boolean isPayoutConsistent() {
        if (grossAmount == null) return feeAmount == null && transferFee == null;
        int fee = feeOf(grossAmount, feeRate);
        int transfer = transferFee != null ? transferFee : 0;
        return feeAmount != null && feeAmount == fee && totalAmount == grossAmount - fee - transfer;
    }
}
