package com.ttwijang.cms.entity;

import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Entity
@NoArgsConstructor
public class PaymentRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer idx;
    private String orderId;
    private String orderName;
    private int status;
    private String userUid;
    private int amount;

    /** 결제 용도 — 승인 콜백에서 캐시 충전/팀 가입비 중 무엇으로 처리할지 분기하는 기준 */
    @Enumerated(EnumType.STRING)
    private PaymentPurpose purpose;

    /** 용도별 참조 대상 (TEAM_JOIN_FEE면 teamUid) */
    private String referenceUid;

    public PaymentRequest(String orderId, String orderName, String userUid, int amount,
            PaymentPurpose purpose, String referenceUid) {
        this.orderId = orderId;
        this.orderName = orderName;
        this.userUid = userUid;
        this.amount = amount;
        this.purpose = purpose;
        this.referenceUid = referenceUid;
    }

    public enum PaymentPurpose {
        CASH_CHARGE, TEAM_JOIN_FEE
    }
}
