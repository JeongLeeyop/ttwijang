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
 * 팀 월 회비 정기결제(빌링) 구독 정보.
 * 회원이 팀 가입 시 등록한 카드의 KG이니시스 이니라이트페이 빌링키(billkey)를 보관하고,
 * 매월 billingDay에 자동 청구되는 구독 단위.
 * (컬럼/필드명은 Toss에서 이관하던 시절 이름이 일부 남아있음 — 상세는 api/teamfee/CLAUDE.md)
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
        /**
         * 빌키는 발급됐지만 첫 달 청구가 아직 안 된 상태.
         *
         * 매뉴얼(manual.inicis.com/pay/bill.html)이 "빌링키발급과 빌링승인 API를 반드시 분리하여 연동"
         * (결과페이지 새로고침 시 중복결제)이라고 요구해서, returnUrl에서는 빌키만 저장하고 첫 청구는
         * 별도 요청(TeamFeeBillingService.chargeFirstMonth)으로 분리했다. 그 사이 상태가 PENDING이다.
         * 자동 청구 배치(runDailyBilling)는 ACTIVE만 청구하므로 PENDING은 중복 청구되지 않는다.
         */
        PENDING,
        ACTIVE,
        CANCELLED
    }
}
