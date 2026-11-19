<template>
  <div class="legal-page">
    <div class="hero-section">
      <div class="hero-logo">📄</div>
      <h1 class="hero-brand">이용약관</h1>
      <p class="hero-tagline">뛰장(운영사: 리볼브) 서비스 이용약관</p>
    </div>

    <div class="content-area">
      <section class="card-section">
        <h3 class="article-title">제1조 (목적)</h3>
        <p class="article-body">
          이 약관은 리볼브(이하 "회사")가 제공하는 풋살 매칭 플랫폼 "뛰장"(이하 "서비스")의
          이용과 관련하여 회사와 회원 간의 권리, 의무 및 책임사항, 기타 필요한 사항을 규정함을
          목적으로 합니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제2조 (정의)</h3>
        <p class="article-body">
          1. "서비스"란 회사가 제공하는 팀 생성/관리, 매치 예약, 리그 참가, 게스트 모집,
          캐시 충전 및 결제 등 뛰장 애플리케이션 및 웹을 통해 제공되는 모든 기능을 말합니다.<br><br>
          2. "회원"이란 이 약관에 동의하고 회사와 이용계약을 체결하여 서비스를 이용하는 자를 말합니다.<br><br>
          3. "캐시"란 서비스 내 매치 참가비, 리그 참가비 등 유료 서비스 결제에 사용되는
          회사가 발행하는 선불 전자지급수단을 말합니다.<br><br>
          4. "팀"이란 회원이 서비스 내에서 생성하거나 가입한 풋살 동호회 단위를 말합니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제3조 (약관의 효력 및 변경)</h3>
        <p class="article-body">
          1. 이 약관은 서비스 화면에 게시하거나 기타의 방법으로 회원에게 공지함으로써 효력을 발생합니다.<br><br>
          2. 회사는 관련 법령을 위반하지 않는 범위에서 이 약관을 개정할 수 있으며, 개정 시 적용일자 및
          개정사유를 명시하여 적용일자 7일 전부터 공지합니다. 다만 회원에게 불리한 변경의 경우 30일
          전부터 공지합니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제4조 (회원가입)</h3>
        <p class="article-body">
          1. 회원가입은 카카오, 네이버, 애플, 이메일 등 회사가 제공하는 방법으로 본인 정보를 제공하고
          이 약관에 동의함으로써 체결됩니다.<br><br>
          2. 만 14세 미만은 회원가입을 할 수 없습니다.<br><br>
          3. 회사는 실명이 아니거나 타인의 정보를 도용한 경우, 허위 정보를 기재한 경우 이용계약을
          해지하거나 서비스 이용을 제한할 수 있습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제5조 (서비스의 내용)</h3>
        <p class="article-body">
          회사는 다음과 같은 서비스를 제공합니다.<br><br>
          1. 팀 생성 및 관리 서비스<br>
          2. 매치(경기) 예약 및 참가 신청 서비스<br>
          3. 리그 참가 및 일정/순위 조회 서비스<br>
          4. 게스트 모집 및 참가 서비스<br>
          5. 캐시 충전 및 참가비 결제 서비스<br>
          6. 매너 평가 및 커뮤니티 기능
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제6조 (캐시의 충전 및 이용)</h3>
        <p class="article-body">
          1. 회원은 회사가 정한 방법(계좌이체, 가상계좌 등 전자지급결제대행사를 통한 결제)으로
          캐시를 충전할 수 있습니다.<br><br>
          2. 캐시는 매치 참가비, 리그 참가비 등 서비스 내 유료 항목 결제에만 사용할 수 있으며,
          현금으로 인출할 수 없습니다.<br><br>
          3. 캐시의 환불에 관한 사항은 별도의 <router-link to="/refund-policy">환불정책</router-link>에 따릅니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제7조 (팀 수입의 정산 및 수수료)</h3>
        <p class="article-body">
          1. 회원이 팀에 결제한 매치 참가비, 팀 가입비, 팀 월 회비, 팀 광고비(이하 "팀 수입")는 회사가 결제를
          대행하여 받은 뒤 월 단위로 정산하여 팀 운영자가 등록한 계좌로 지급합니다.<br><br>
          2. 회사는 정산 시 팀 수입 합계에서 정산 수수료(현재 {{ feeRateText }})와 송금 수수료(정산 1회당
          현재 {{ transferFeeText }})를 공제한 금액을 지급합니다.<br><br>
          3. 정산 수수료율과 송금 수수료는 회사 정책에 따라 변경될 수 있으며, 변경 시 제3조에 따라 사전에
          공지합니다. 변경된 수수료는 변경 이후 새로 확정되는 정산부터 적용되며, 이미 확정된 정산에는 적용되지 않습니다.<br><br>
          4. 매치 참가비는 경기 완료 후 회사가 정한 기간이 지난 뒤 정산되며, 정산 전에 취소·환불된 금액은
          정산 금액에서 차감됩니다. 수수료를 공제한 지급액이 0원 이하인 경우 다음 정산으로 이월됩니다.<br><br>
          5. 팀 운영자는 팀 관리의 회비·회원 관리 &gt; 월별 수입 화면에서 정산 내역과 공제된 수수료를 확인할 수 있습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제8조 (회원의 의무 및 금지행위)</h3>
        <p class="article-body">
          회원은 다음 각 호의 행위를 하여서는 안 됩니다.<br><br>
          1. 타인의 정보 도용 또는 허위 정보 등록<br>
          2. 매치·리그·게스트 모집 관련 허위 신청 및 상습적 불참<br>
          3. 타 회원에 대한 욕설, 비방, 명예훼손 등 부적절한 행위<br>
          4. 서비스의 정상적인 운영을 방해하는 행위<br>
          5. 관련 법령 및 이 약관을 위반하는 행위
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제9조 (계약 해지 및 이용 제한)</h3>
        <p class="article-body">
          1. 회원은 언제든지 마이페이지를 통해 이용계약 해지(회원탈퇴)를 요청할 수 있습니다.<br><br>
          2. 회사는 회원이 제8조의 금지행위를 한 경우 사전 통지 후 서비스 이용을 제한하거나
          이용계약을 해지할 수 있습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제10조 (면책조항)</h3>
        <p class="article-body">
          1. 회사는 천재지변, 시설 점검 등 불가항력으로 인해 서비스를 제공할 수 없는 경우
          책임이 면제됩니다.<br><br>
          2. 회사는 회원 간 매치·리그·게스트 모집 등 오프라인 경기 진행 과정에서 발생하는
          안전사고, 분쟁에 대해 직접적인 책임을 지지 않으며, 원만한 해결을 위해 노력합니다.<br><br>
          3. 회사는 회원이 서비스를 통해 얻은 정보로 인한 손해에 대해 책임을 지지 않습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">제11조 (분쟁해결)</h3>
        <p class="article-body">
          이 약관과 관련하여 회사와 회원 간 분쟁이 발생한 경우, 회사의 주소지를 관할하는 법원을
          전속 관할 법원으로 합니다.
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
import { getFeePolicy, FeePolicy } from '@/api/settlement';
import { feeRateLabel, transferFeeLabel } from '@/utils/feePolicy';

@Component({ name: 'TermsPage' })
export default class TermsPage extends Vue {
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

.article-body a {
  color: #061da1;
  font-weight: 600;
  text-decoration: underline;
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
