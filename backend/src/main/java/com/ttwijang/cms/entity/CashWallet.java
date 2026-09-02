package com.ttwijang.cms.entity;

import java.io.Serializable;
import java.time.LocalDateTime;

import javax.persistence.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.UpdateTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 캐시 지갑 엔티티
 * 사용자 캐시 잔액 관리
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "cash_wallet")
public class CashWallet implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    private String uid;

    // 사용자 UID
    @Column(nullable = false, unique = true)
    private String userUid;

    // 현재 잔액
    @Column(columnDefinition = "INT DEFAULT 0")
    private Integer balance;

    // 누적 충전 금액
    @Column(columnDefinition = "INT DEFAULT 0")
    private Integer totalCharged;

    // 누적 사용 금액
    @Column(columnDefinition = "INT DEFAULT 0")
    private Integer totalUsed;

    // 누적 환불 금액
    @Column(columnDefinition = "INT DEFAULT 0")
    private Integer totalRefunded;

    // 마지막 충전일시
    private LocalDateTime lastChargedDate;

    // 캐시 소멸 예정일 — 잔액이 변동될 때마다(충전/사용/적립/환불/관리자조정) 최종 활동일 기준으로 갱신됨.
    // PG 입점 조건상 무기한 보유가 불가해 유효기간을 두며, 기간은 cash.validity-months 설정값을 따름.
    private LocalDateTime expireDate;

    // 소멸 예정 사전 알림 발송 여부 — 잔액 변동으로 expireDate가 갱신되면 다시 false로 초기화
    @Column(columnDefinition = "BOOLEAN DEFAULT false")
    @Builder.Default
    private boolean expireNoticeSent = false;

    @CreationTimestamp
    private LocalDateTime createdDate;

    @UpdateTimestamp
    private LocalDateTime updatedDate;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "userUid", insertable = false, updatable = false)
    private User user;
}
