package com.ttwijang.cms.entity;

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
     * 월별 정산서 자동 생성 사용 여부.
     *
     * ON이면 매월 autoSettleDay일 오전 2시에 전월 정산서를 PENDING으로 만들어 둔다(관리자 작업 목록).
     * **실제 이체와 완료 처리는 자동으로 하지 않는다** — 돈을 보내지도 않고 "완료"로 찍으면
     * 지급된 적 없는 정산이 완료로 남기 때문. 관리자가 은행에서 이체한 뒤 직접 완료 처리한다.
     *
     * (2026-09 이전에는 Toss 페이아웃 API로 자동 이체까지 했으나, PG를 KG이니시스로 옮기면서 제거함
     *  — 이니시스 지급대행(AML)은 별도 부가서비스 계약이 필요하고, Toss 페이아웃은 Enterprise 계약이 필요했다.
     *  DB 컬럼명은 use_toss_payout → auto_settle_enabled 로 변경됨, DB_MIGRATIONS.md 참고)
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

    // 정산 비고/안내문
    @Column(length = 500)
    private String description;
}
