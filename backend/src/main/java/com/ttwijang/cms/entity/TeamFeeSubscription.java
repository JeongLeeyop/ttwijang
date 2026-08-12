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
 * 팀 월 회비 정기결제(빌링) 구독 정보
 * 회원이 팀 가입 시 등록한 카드의 Toss 빌링키를 보관하고,
 * 매월 billingDay에 자동 청구되는 구독 단위
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "team_fee_subscription")
public class TeamFeeSubscription implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    private String uid;

    @Column(nullable = false)
    private String teamUid;

    @Column(nullable = false)
    private String userUid;

    @Column(nullable = false)
    private String customerKey;

    @Column(nullable = false)
    private String billingKey;

    private String cardCompany;

    private String cardNumberMasked;

    // 매월 자동 청구되는 일자 (구독 등록일 기준)
    @Column(nullable = false)
    private Integer billingDay;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubscriptionStatus status;

    @CreationTimestamp
    private LocalDateTime createdDate;

    public enum SubscriptionStatus {
        ACTIVE, CANCELLED
    }
}
