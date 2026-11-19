package com.ttwijang.cms.entity;

import java.io.Serializable;
import java.time.LocalDateTime;

import javax.persistence.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.GenericGenerator;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 캐시 거래 내역 엔티티
 * 충전, 사용, 환불, 적립, 취소 내역 관리
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "cash_transaction")
public class CashTransaction implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    private String uid;

    // 지갑 UID
    @Column(nullable = false)
    private String walletUid;

    // 사용자 UID
    @Column(nullable = false)
    private String userUid;

    // 거래 유형 (CHARGE: 충전, USE: 사용, REFUND: 환불, EARN: 적립, CANCEL: 취소, TEAM_FEE: 팀 월회비 정기결제, SETTLEMENT: 팀 정산금 지급)
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private TransactionType type;

    // 거래 금액 (양수: 입금, 음수: 출금)
    // TEAM_FEE는 카드로 직접 청구되는 결제라 지갑 잔액과 무관 — amount는 청구액(항상 양수) 표시용, balanceAfter는 변동 없음
    // SETTLEMENT도 마찬가지 — 정산금은 팀 운영자 은행 계좌로 송금되므로 지갑 잔액과 무관한 기록
    @Column(nullable = false)
    private Integer amount;

    // 거래 후 잔액
    @Column(nullable = false)
    private Integer balanceAfter;

    // 거래 설명
    private String description;

    // 관련 결제 UID
    private String paymentUid;

    // 관련 매치/게스트 UID
    private String referenceUid;

    // 관련 타입 (MATCH, GUEST, SPONSORSHIP 등)
    private String referenceType;

    // 거래 상태 (PENDING: 대기, COMPLETED: 완료, FAILED: 실패, CANCELLED: 취소)
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private TransactionStatus status;

    // ── 아래 3개는 캐시가 적립되는 건(CHARGE/EARN)에만 채워지는 "소멸 관리 단위(lot)" 필드 ──
    // PG 입점 조건이 "결제한 시점부터 1년 이내 소진"이라, 충전 건마다 자기 충전일 기준으로 소멸일을
    // 갖고 사용 시 소멸이 임박한 건부터 차감됨(FIFO). 지갑 단위로 관리하면 계속 이용하는 사용자의
    // 포인트가 무기한 연장되어 조건을 위반하게 되므로 건별로 관리해야 함.

    // 이 충전/적립 건에서 아직 소진되지 않고 남은 금액
    private Integer remainingAmount;

    // 이 건의 소멸 예정일 (충전일 + cash.validity-months)
    private LocalDateTime expireDate;

    // 소멸 예정 사전 알림 발송 여부
    @Column(columnDefinition = "BOOLEAN DEFAULT false")
    @Builder.Default
    private boolean expireNoticeSent = false;

    @CreationTimestamp
    private LocalDateTime createdDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "userUid", insertable = false, updatable = false)
    private User user;

    public enum TransactionType {
        CHARGE, USE, REFUND, EARN, CANCEL,
        /**
         * 팀 월 회비 — 카드로 직접 청구되므로 지갑 잔액과 무관한 **기록성 엔트리**.
         * 잔액 계산 로직에서 합산하면 안 됨.
         */
        TEAM_FEE,
        /**
         * @deprecated 2026-09부터 가입비는 보유 캐시에서 차감되므로 `USE`(referenceType='TEAM_JOIN_FEE')로
         *             기록된다. 이 타입으로는 더 이상 새 거래가 생기지 않는다 — 과거 데이터 호환용으로만 남김.
         */
        @Deprecated
        TEAM_JOIN_FEE,
        EXPIRE,
        /**
         * 팀 정산금 지급 — 팀 운영자 **은행 계좌로 송금**된 금액의 **기록성 엔트리**(TEAM_FEE와 같은 성격).
         * 지갑 잔액과 무관하므로 잔액 계산에서 합산하면 안 된다. referenceType='SETTLEMENT', referenceUid=settlement.uid.
         * 정산이 COMPLETED가 되는 트랜잭션 안에서 CashService.recordSettlementPayout으로만 만든다.
         */
        SETTLEMENT
    }

    public enum TransactionStatus {
        PENDING, COMPLETED, FAILED, CANCELLED
    }
}
