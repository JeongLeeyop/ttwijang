package com.ttwijang.cms.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.Getter;

/**
 * 기능 on/off 플래그.
 *
 * 코드를 지우지 않고 노출만 막아야 하는 경우에 사용 — 지금은 "팀 가입비(일반결제)"가 그 대상임.
 */
@Getter
@Component
public class FeatureFlags {

    /**
     * 팀 가입비(1회성 일반결제) 노출 여부.
     *
     * ⚠️ 2026-09 현재 <b>false</b> — KG이니시스가 "일반결제와 포인트충전(환금성) 계약은 동시 진행 불가"라
     * 안내해 포인트충전 + 정기결제를 먼저 계약하기로 했기 때문. 계약하지 않은 결제수단이 사이트에
     * 노출되면 심사에서 문제가 되므로 기능 자체를 감춤(구현은 그대로 두고 노출만 차단).
     *
     * 끄면 이렇게 동작함:
     * - 팀 상세/모집목록/가입현황 응답에서 joinFee가 null로 내려가 화면에 표시되지 않음
     * - 가입 승인 시 가입비를 요구하지 않음(월 회비만 결제하면 가입 확정)
     * - 가입비 결제 준비 API는 예외 반환
     *
     * 일반결제 계약이 완료되면 true로 바꾸면 되는데, 그때 <b>가입비 전용 MID 분리</b>가 먼저 필요함 —
     * 현재 가입비는 포인트충전과 같은 MID(inicis.mid)를 쓰고 있어 용도가 섞임. teamfee/CLAUDE.md 참고.
     */
    @Value("${features.join-fee-enabled:false}")
    private boolean joinFeeEnabled;
}
