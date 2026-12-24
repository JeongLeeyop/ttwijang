package com.ttwijang.cms.entity;

import java.math.BigDecimal;

import javax.persistence.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "settlement_config")
public class SettlementConfig {

    @Id
    private Long id; // 항상 1 (단일 행)

    // 경기 종료 후 정산 가능까지의 대기 일수
    @Column(nullable = false)
    private Integer settlementDays;

    /**
     * 월별 정산 자동 실행 여부 — ON이면 매월 autoSettleDay일 02:00에 전월 정산서를 만든다(PENDING).
     * 실제 송금은 autoPayoutEnabled가 ON이고 지급 계좌(이니시스 서브몰)가 등록된 팀만 지급 요청까지 한다.
     * ⚠️ 배치가 COMPLETED로 찍는 일은 없다 — 완료는 이니시스 송금결과(clPay=01) 확인이나 관리자 수동 이체 완료로만.
     * (DB 컬럼명은 use_toss_payout → auto_settle_enabled 로 변경됨, DB_MIGRATIONS.md 참고)
     */
    @Column(nullable = false)
    private Boolean autoSettleEnabled;

    /**
     * 자동 정산서 생성 일 (매월 N일).
     * ⚠️ 이니시스 가맹점 정산금 입금일이 매월 8일이므로 그 이후로 잡아야 한다 —
     * 본사 계좌에 돈이 들어오기 전에 팀 지급 작업이 뜨면 이체할 재원이 없다. 기본값 10일.
     */
    @Column(nullable = false)
    private Integer autoSettleDay;

    /**
     * 자동 생성된 정산서를 이니시스 지급대행으로 바로 지급 요청할지 여부 (autoSettleEnabled가 ON일 때만 의미 있음).
     * 서브몰 등록(REGISTERED)된 팀만 요청하고, 미등록 팀은 PENDING으로 남는다.
     */
    @Column(nullable = false)
    private Boolean autoPayoutEnabled;

    /**
     * 정산 수수료율(%) — 팀 정산금에서 떼는 비율. 이니시스 카드 결제 수수료·지급대행 송금 수수료를 회사가 부담하므로
     * 전액 지급하면 정산할수록 손해가 난다(2026-11 도입, 기본 3.2%). 정산서 생성 시점 값이 정산서에 스냅샷된다.
     * 앱의 이용약관(terms.vue 제7조)·서비스 안내(serviceInfo.vue)·월별 수입(teamMemberFee.vue)은 이 값을 내려받아 표시한다(GET /api/settlement/fee-policy).
     * ⚠️ 올리는 변경은 회원에게 불리한 약관 변경 — 적용 30일 전 공지 후 바꿀 것(약관 제3조).
     */
    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal feeRate;

    /** 송금 수수료(원) — 정산서 1건(=송금 1회)당 정액. 이니시스 지급대행 건당 수수료(500원)를 팀 부담으로 뗀다. 0이면 안 뗌 */
    @Column(nullable = false)
    private Integer transferFee;

    // 정산 비고/안내문
    @Column(length = 500)
    private String description;
}
