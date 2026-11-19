<template>
  <div class="legal-page">
    <div class="hero-section">
      <div class="hero-logo">⚽</div>
      <h1 class="hero-brand">서비스 제공방법 및 제공기간</h1>
      <p class="hero-tagline">뛰장(운영사: 리볼브) 서비스 이용 안내</p>
    </div>

    <div class="content-area">
      <section class="card-section">
        <h3 class="article-title">1. 서비스 제공방법</h3>
        <p class="article-body">
          1. 뛰장은 모바일 앱 및 웹을 통해 전자적으로 제공되는 온라인 서비스입니다.<br><br>
          2. 회원가입 완료 즉시 팀 생성/가입, 매치 예약, 리그 참가, 게스트 모집 등 모든 서비스를
          이용할 수 있습니다.<br><br>
          3. 캐시 충전은 전자지급결제대행사(KG이니시스)를 통한 결제 승인 즉시 캐시 잔액에
          반영됩니다.<br><br>
          4. 매치·리그 참가 신청은 캐시 결제(차감) 완료 즉시 신청 처리가 완료됩니다.<br><br>
          5. {{ joinFeeEnabled ? '가입비·월 회비가' : '월 회비가' }} 설정된 팀은 운영자가 가입을 승인한 뒤 마이페이지에서 결제를 완료해야
          가입이 최종 확정됩니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">2. 서비스 제공기간</h3>
        <p class="article-body">
          1. 서비스는 회원가입일로부터 이용계약 해지(회원탈퇴)일까지 연중무휴 24시간 제공됨을
          원칙으로 합니다.<br><br>
          2. 다만 시스템 점검, 서버 증설 및 교체, 천재지변, 통신 장애 등 불가피한 사유가 있는 경우
          서비스 제공이 일시 중단될 수 있으며, 사전에 공지사항을 통해 안내합니다.<br><br>
          3. 충전한 캐시의 유효기간은 <strong>결제일(충전일)로부터 1년</strong>이며, 충전 건별로
          각각 적용됩니다. 이후 서비스를 이용하더라도 유효기간은 연장되지 않습니다.<br><br>
          4. 캐시를 사용할 때는 <strong>소멸일이 가장 가까운 충전 건부터 순서대로</strong> 차감됩니다.<br><br>
          5. 유효기간이 만료되면 해당 충전 건의 잔여 캐시는 소멸되며, 소멸 30일 전에 앱 알림으로
          사전 안내해 드립니다. 소멸된 캐시는 복구되지 않으므로 기간 내에 사용하시기 바랍니다.<br><br>
          6. 회사의 사정으로 서비스를 종료하는 경우 종료일 30일 전까지 공지사항을 통해 사전 고지합니다.
        </p>
      </section>

      <!-- 가입비(일반결제)는 PG 계약 전까지 노출하지 않음 — @/config/features 참고 -->
      <section v-if="joinFeeEnabled" class="card-section">
        <h3 class="article-title">3. 팀 가입비 안내 (1회성 결제)</h3>
        <p class="article-body">
          1. 가입비는 팀 운영자가 설정하는 선택 항목으로, 설정된 팀에 한해 발생합니다.<br><br>
          2. 가입 신청 후 팀 운영자가 승인하면 마이페이지 &gt; 정기결제 관리 화면에서 가입비를
          결제할 수 있으며, 결제 완료 시점에 가입이 확정됩니다.<br><br>
          3. 가입비는 회원님이 보유한 캐시(포인트)에서 1회 차감되며, 이후 반복 청구되지 않습니다.
          보유 캐시가 부족한 경우 먼저 캐시를 충전한 뒤 결제하실 수 있습니다.<br><br>
          4. 결제된 가입비는 정산 수수료와 송금 수수료를 공제한 뒤 해당 팀 운영자에게 정산되어 지급됩니다(아래 팀 수입 정산 안내 참고).
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">{{ joinFeeEnabled ? '4' : '3' }}. 팀 월 회비 정기결제 안내</h3>
        <p class="article-body">
          1. 월 회비는 팀 운영자가 설정하는 선택 항목으로, 설정된 팀에 한해 발생합니다.<br><br>
          2. 가입 신청 후 팀 운영자가 승인하면 마이페이지 &gt; 정기결제 관리 화면에서 전자지급결제대행사
          (KG이니시스)의 카드 정기결제(빌링) 등록을 진행하며, 카드 등록과 동시에 첫 회비가
          결제되고 가입이 확정됩니다.<br><br>
          3. 이후 매월 카드 등록일과 같은 날짜에 등록된 카드로 회비가 자동 청구됩니다.<br><br>
          4. 회비 청구가 실패하면 재결제가 완료되기 전까지 해당 팀의 리그 경기 신청 등 서비스 이용이
          제한됩니다.<br><br>
          5. 정기결제는 마이페이지 &gt; 정기결제 관리에서 언제든 해지할 수 있으며, 해지 시 다음
          청구부터 자동결제가 중단됩니다.<br><br>
          6. 정기결제로 청구된 회비는 정산 수수료와 송금 수수료를 공제한 뒤 각 팀 운영자에게 매월 정산되어 지급됩니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">{{ joinFeeEnabled ? '5' : '4' }}. 팀 수입 정산 안내 (팀 운영자)</h3>
        <p class="article-body">
          1. 팀에 결제된 매치 참가비{{ joinFeeEnabled ? ', 가입비' : '' }}, 월 회비, 광고비는 매월 한 번 정산되어
          팀 운영자가 등록한 계좌로 지급됩니다.<br><br>
          2. 지급액은 다음과 같이 계산됩니다.<br>
          <strong>지급액 = 팀 수입 합계 − 정산 수수료({{ feeRateText }}) − 송금 수수료({{ transferFeeText }}, 정산 1회당)</strong><br>
          정산 수수료는 결제 대행 수수료 등 결제·정산 처리 비용을 위해 공제하며, 원 단위 미만은 버립니다.<br><br>
          3. 매치 참가비는 경기 완료 후 일정 기간이 지난 뒤 정산되며, 정산 전에 취소·환불된 금액은 차감됩니다.
          수수료를 공제한 지급액이 0원 이하이면 다음 달로 이월됩니다.<br><br>
          4. 수수료는 회사 정책에 따라 변경될 수 있으며, 변경 시 사전에 공지하고 이후 새로 확정되는 정산부터
          적용합니다.<br><br>
          5. 정산 내역과 공제된 수수료는 회비·회원 관리 &gt; 월별 수입 화면에서 확인할 수 있습니다.
        </p>
      </section>

      <section class="card-section">
        <p class="article-effective">시행일: 2026년 7월 16일</p>
      </section>

      <div class="legal-links">
        <router-link to="/business-info">사업자정보</router-link>
        <span class="dot">·</span>
        <router-link to="/terms">이용약관</router-link>
        <span class="dot">·</span>
        <router-link to="/privacy">개인정보처리방침</router-link>
        <span class="dot">·</span>
        <router-link to="/refund-policy">환불정책</router-link>
      </div>

      <div class="bottom-space"></div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { JOIN_FEE_ENABLED } from '@/config/features';
import { getFeePolicy, FeePolicy } from '@/api/settlement';
import { feeRateLabel, transferFeeLabel } from '@/utils/feePolicy';

@Component({ name: 'ServiceInfoPage' })
export default class ServiceInfoPage extends Vue {
  private joinFeeEnabled = JOIN_FEE_ENABLED;

  private feePolicy: FeePolicy | null = null;

  get feeRateText(): string {
    return feeRateLabel(this.feePolicy);
  }

  get transferFeeText(): string {
    return transferFeeLabel(this.feePolicy);
  }

  async created(): Promise<void> {
    try {
      const res = await getFeePolicy();
      this.feePolicy = res.data;
    } catch {
      // 못 불러오면 "회사가 정한" 문구로 표시
    }
  }

  mounted(): void {
    const el = document.querySelector('.auth-layout') as HTMLElement | null;
    if (el) el.style.overflow = 'auto';
  }

  beforeDestroy(): void {
    const el = document.querySelector('.auth-layout') as HTMLElement | null;
    if (el) el.style.overflow = '';
  }
}
</script>

<style scoped>
.legal-page {
  background: #f4f6fb;
  max-width: 480px;
  margin: 0 auto;
  min-height: 100%;
}

.hero-section {
  background: linear-gradient(160deg, #061da1 0%, #0d2fd4 50%, #1e46f0 100%);
  padding: 60px 20px 32px;
  margin-top: 20px;
  text-align: center;
  color: #fff;
}

.hero-logo {
  font-size: 40px;
  margin-bottom: 8px;
}

.hero-brand {
  font-size: 22px;
  font-weight: 900;
  letter-spacing: -1px;
  margin: 0 0 6px;
}

.hero-tagline {
  font-size: 13px;
  font-weight: 600;
  color: rgba(255,255,255,0.75);
}

.content-area {
  padding: 16px;
}

.card-section {
  background: #fff;
  border-radius: 16px;
  padding: 18px;
  margin-bottom: 12px;
  box-shadow: 0 2px 8px rgba(6,29,161,0.06);
}

.article-title {
  font-size: 14px;
  font-weight: 800;
  color: #111;
  margin: 0 0 10px;
}

.article-body {
  font-size: 13px;
  color: #555;
  line-height: 1.8;
}

.article-effective {
  font-size: 12px;
  color: #999;
  text-align: center;
  margin: 0;
}

.legal-links {
  text-align: center;
  font-size: 12px;
  color: #888;
  padding: 8px 0 4px;
}

.legal-links a {
  color: #061da1;
  text-decoration: none;
  font-weight: 600;
}

.legal-links .dot {
  margin: 0 8px;
  color: #ccc;
}

.bottom-space {
  height: 40px;
}
</style>
