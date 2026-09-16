<template>
  <div class="legal-page">
    <div class="hero-section">
      <div class="hero-logo">💳</div>
      <h1 class="hero-brand">환불정책</h1>
      <p class="hero-tagline">캐시 및 참가비 환불 안내</p>
    </div>

    <div class="content-area">
      <section class="card-section">
        <h3 class="article-title">1. 캐시 충전 환불</h3>
        <p class="article-body">
          1. <strong>충전일로부터 7일 이내</strong>의 충전 건에 한해 환불 신청이 가능합니다. 마이페이지 >
          캐쉬 사용내역 > 환불 신청 메뉴에서 환불 대상 충전 내역을 선택해 신청할 수 있습니다.<br><br>
          2. 환불 신청 시 원래 결제하신 <strong>신용카드로 자동 환불</strong>되며,
          영업일 기준 1~3일 이내 처리됩니다.<br><br>
          3. 충전일로부터 7일이 경과한 충전 건은 환불 신청 대상에서 제외됩니다.<br><br>
          4. 이미 매치·리그 참가비 등으로 사용되어 잔액이 부족한 경우, 사용되지 않고 남은 금액 범위
          내에서만 환불 신청이 가능합니다.<br><br>
          5. 충전한 캐시의 유효기간은 <strong>결제일(충전일)로부터 1년</strong>이며 충전 건별로
          각각 적용됩니다. 이후 서비스를 이용하더라도 유효기간은 연장되지 않으며, 캐시 사용 시
          소멸일이 가장 가까운 충전 건부터 차감됩니다. 유효기간이 만료되면 잔여 캐시는 소멸되고
          소멸 30일 전 앱 알림으로 사전 안내해 드립니다. <strong>소멸된 캐시는 환불 대상이
          아닙니다.</strong>
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">2. 매치 참가비 환불</h3>
        <p class="article-body">
          1. 매치 참가 신청을 취소하는 경우, 매치 시작일 기준 회사가 설정한 취소 가능 기한
          (기본 1일 전)까지 신청을 취소하면 결제한 참가비 전액이 캐시로 자동 환불됩니다.<br><br>
          2. 취소 가능 기한이 지난 후에는 참가 취소 및 환불이 제한될 수 있습니다.<br><br>
          3. 운영자(주최자)가 매치를 취소하는 경우, 참가 신청한 모든 회원에게 참가비 전액이
          자동으로 환불됩니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">3. 리그 경기 참가</h3>
        <p class="article-body">
          리그에 소속된 팀 회원이 개별 리그 경기에 참가 신청하는 것은 무료이며 별도의 참가비가
          부과되지 않으므로 환불 대상이 아닙니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">4. 리그 팀 참가비 환불</h3>
        <p class="article-body">
          팀 단위로 리그에 참가 신청할 때 결제하는 리그 참가비는 자동 환불 대상이 아닙니다. 리그 시작
          전 팀 참가를 철회하고자 하는 경우 고객센터(010-8554-3951)로 문의해 주시면 확인 후 캐시로
          환급해 드리며, 이후 위 캐시 환불 신청 절차를 통해 환불받으실 수 있습니다.
        </p>
      </section>

      <!-- 가입비(일반결제)는 PG 계약 전까지 노출하지 않음 — @/config/features 참고 -->
      <section v-if="joinFeeEnabled" class="card-section">
        <h3 class="article-title">5. 팀 가입비 환불</h3>
        <p class="article-body">
          1. 가입비는 팀 운영자가 설정한 경우에만 발생하며, 팀 운영자의 가입 승인 후 마이페이지 &gt;
          정기결제 관리 화면에서 보유 캐시(포인트)로 1회 결제합니다.<br><br>
          2. <strong>결제일로부터 7일 이내</strong>에는 청약철회(환불)가 가능하며, 고객센터
          (010-8554-3951)로 문의해 주시면 차감된 금액을 캐시로 돌려드립니다. 돌려받은 캐시는 충전
          환불 정책(위 1항)에 따라 원 결제수단으로 환불 신청하실 수 있습니다.<br><br>
          3. 결제일로부터 7일이 경과한 후에는 환불이 제한될 수 있습니다.<br><br>
          4. 팀 탈퇴 시 이미 결제한 가입비는 반환되지 않습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">{{ joinFeeEnabled ? '6' : '5' }}. 팀 월 회비 정기결제</h3>
        <p class="article-body">
          1. 월 회비는 팀 운영자가 설정한 경우에만 발생하며, 팀 운영자의 가입 승인 후 마이페이지 &gt;
          정기결제 관리 화면에서 카드를 등록해 정기결제를 시작합니다. 등록 즉시 첫 회비가 결제되고
          이후 매월 같은 날짜에 자동으로 청구됩니다. 회비는 캐시가 아닌 카드로 직접 결제되므로 캐시
          환불 절차의 적용을 받지 않습니다.<br><br>
          2. 정기결제 해지는 <strong>마이페이지 &gt; 정기결제 관리</strong> 화면에서 직접 하실 수
          있으며, 해지하면 다음 청구부터 자동결제가 중단됩니다.<br><br>
          3. 이미 청구된 당월 회비는 환불되지 않으며, 환불이 필요한 경우 고객센터(010-8554-3951)
          문의를 통해 개별적으로 확인합니다.<br><br>
          4. 회비 결제가 실패하면 재결제 전까지 해당 팀의 리그 경기 신청 등 이용이 제한될 수 있습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">{{ joinFeeEnabled ? '7' : '6' }}. 환불 처리 기간</h3>
        <p class="article-body">
          캐시 충전 환불(자동 처리)은 신청 접수 후 영업일 기준 1~3일 이내 처리됩니다. 그 외 고객센터를
          통한 문의·처리는 영업일 기준 3~5일이 소요될 수 있습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">{{ joinFeeEnabled ? '8' : '7' }}. 민원처리 책임</h3>
        <p class="article-body">
          모든 거래에 대한 책임과 환불, 민원 처리는 <strong>리볼브</strong>에서 진행합니다.<br><br>
          민원담당자: 장규인 (010-8554-3951)
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">{{ joinFeeEnabled ? '9' : '8' }}. 문의</h3>
        <p class="article-body">
          환불 관련 문의는 고객센터(010-8554-3951)로 연락해 주시기 바랍니다.
        </p>
      </section>

      <section class="card-section">
        <p class="article-effective">시행일: 2026년 7월 16일</p>
      </section>

      <div class="bottom-space"></div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { JOIN_FEE_ENABLED } from '@/config/features';

@Component({ name: 'RefundPolicyPage' })
export default class RefundPolicyPage extends Vue {
  private joinFeeEnabled = JOIN_FEE_ENABLED;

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
  font-size: 26px;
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

.bottom-space {
  height: 40px;
}
</style>
