package com.ttwijang.cms.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.Getter;

/**
 * 기능 on/off 플래그.
 *
 * 코드를 지우지 않고 노출만 막아야 하는 경우에 사용.
 */
@Getter
@Component
public class FeatureFlags {

    /**
     * 팀 가입비(1회성) 노출 여부 — 가입비는 보유 캐시 차감으로 결제(TeamJoinFeeService).
     *
     * 끄면 이렇게 동작함:
     * - 팀 상세/모집목록/가입현황 응답에서 joinFee가 null로 내려가 화면에 표시되지 않음
     * - 가입 승인 시 가입비를 요구하지 않음(월 회비만 결제하면 가입 확정)
     * - 가입비 결제 API는 예외 반환
     *
     * 값은 application.yml `features.join-fee-enabled`(2026-09-30부터 true). 프론트 JOIN_FEE_ENABLED와 맞출 것.
     */
    @Value("${features.join-fee-enabled:false}")
    private boolean joinFeeEnabled;
}
