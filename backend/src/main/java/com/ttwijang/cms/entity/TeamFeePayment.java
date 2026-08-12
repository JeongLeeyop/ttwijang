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
 * 팀 월 회비 정기결제 청구 내역 (매월 1건)
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "team_fee_payment")
public class TeamFeePayment implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    private String uid;

    @Column(nullable = false)
    private String subscriptionUid;

    @Column(nullable = false)
    private String teamUid;

    @Column(nullable = false)
    private String userUid;

    @Column(nullable = false)
    private Integer amount;

    // "YYYY-MM"
    @Column(nullable = false, length = 7)
    private String period;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    private String tossPaymentKey;

    private LocalDateTime paidDate;

    @Column(length = 500)
    private String failReason;

    @CreationTimestamp
    private LocalDateTime createdDate;

    public enum PaymentStatus {
        PAID, FAILED
    }
}
