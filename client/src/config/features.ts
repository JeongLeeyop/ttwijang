/**
 * 기능 on/off 플래그 — 백엔드 `features.*`(com.ttwijang.cms.config.FeatureFlags)와 값을 맞춰야 함.
 */

/**
 * 팀 가입비(1회성) 노출 여부 — 2026-09-30 활성화.
 *
 * 가입비는 카드 일반결제가 아니라 **보유 캐시(포인트) 차감**으로 결제한다(백엔드 TeamJoinFeeService).
 * 이미 계약된 포인트충전 범위 안이라 일반결제 계약·별도 MID가 필요 없다.
 *
 * 끌 때는 백엔드 `features.join-fee-enabled`와 함께 false로 바꿀 것. 금액 표시는 백엔드가 joinFee를
 * null로 내려 자동으로 숨겨지지만, 아래 정적 UI는 이 플래그로 직접 가린다:
 *  - recruitmentCreate.vue : 가입비 입력란
 *  - serviceInfo.vue       : "팀 가입비 안내" 섹션
 *  - refundPolicy.vue      : "팀 가입비 환불" 섹션
 */
export const JOIN_FEE_ENABLED = true;
