package com.ttwijang.cms.entity;

import javax.persistence.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 정산 원장 — 결제 1건이 어느 정산서로 지급됐는지 기록한다.
 *
 * UNIQUE(source_type, source_uid)로 **같은 결제 건이 두 번 정산되는 것을 DB가 막는다.**
 * 정산서 금액(Settlement.totalAmount)은 항상 이 테이블의 SUM(amount)로만 만든다.
 * 행은 SettlementRepository.insertItems(INSERT ... SELECT)로만 넣는다.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "settlement_item")
public class SettlementItem {

    /** cash_transaction.uid를 가리킴 */
    public static final String SOURCE_CASH = "CASH";
    /** team_fee_payment.uid를 가리킴 */
    public static final String SOURCE_TEAM_FEE = "TEAM_FEE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String settlementUid;

    @Column(nullable = false, length = 20)
    private String sourceType;

    @Column(nullable = false)
    private String sourceUid;

    /** MATCH | MONTHLY_FEE | JOIN_FEE | SPONSORSHIP */
    @Column(nullable = false, length = 20)
    private String itemType;

    /** 매치 신청 취소 환불 건은 음수 */
    @Column(nullable = false)
    private Integer amount;
}
