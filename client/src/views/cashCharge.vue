<template>
  <div class="content cash-charge-page">
    <div class="form-container">
      <h3 class="section-title">미리 충전하고 편리하게 사용하세요!</h3>

      <div class="charge-section">
        <label class="section-label">충전할 금액</label>
        <div class="amount-grid">
          <button
            v-for="amount in chargeAmounts"
            :key="amount"
            :class="['amount-button', { active: selectedAmount === amount }]"
            @click="selectAmount(amount)"
          >
            {{ formatCurrency(amount) }}원
          </button>
        </div>
        <div class="current-cash">
          보유 캐쉬 <strong>{{ formatCurrency(currentBalance) }}원</strong>
        </div>
      </div>

      <button
        class="submit-button"
        :disabled="!selectedAmount || isCharging"
        @click="handleCharge"
      >
        <i v-if="isCharging" class="el-icon-loading"></i>
        {{ isCharging ? '처리 중...' : '충전 신청하기' }}
      </button>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import $ from 'jquery';
import { getWallet } from '@/api/cash';
import { preparePayment } from '@/api/payment';
import { UserModule } from '@/store/modules/user';
import { isNativeApp, isIOS, APP_SCHEME } from '@/utils/nativeApp';

@Component({
  name: 'CashCharge',
})
export default class CashCharge extends Vue {
  private chargeAmounts = [
    5000, 8000, 10000,
    12000, 15000, 20000,
    25000, 30000, 50000,
  ];

  private selectedAmount: number | null = null;

  private currentBalance = 0;

  private isCharging = false;

  async created(): Promise<void> {
    await this.loadWallet();
  }

  private async loadWallet(): Promise<void> {
    try {
      const response = await getWallet();
      if (response.data) {
        this.currentBalance = response.data.balance || 0;
      }
    } catch (error) {
      console.warn('지갑 정보 로드 실패:', error);
    }
  }

  private selectAmount(amount: number): void {
    this.selectedAmount = amount;
  }

  private formatCurrency(value: number): string {
    return value.toLocaleString('ko-KR');
  }

  private loadInicisScript(): Promise<void> {
    return new Promise((resolve, reject) => {
      if ((window as any).INIPayPro) {
        resolve();
        return;
      }
      // INIPayPro_v2.js는 결제창 위치 계산 등에 전역 jQuery($)가 있다고 가정하고 동작함.
      // 이 프로젝트는 jQuery를 모듈로만 쓰고 전역으로 노출하지 않아 "$ is not defined" 오류와
      // 모바일에서 결제창이 화면 밖으로 벗어나는 문제가 발생했음 — SDK 로드 전에 전역으로 노출해야 함.
      (window as any).$ = $;
      (window as any).jQuery = $;
      const script = document.createElement('script');
      script.src = 'https://paypro.inicis.com/std/payment/js/INIPayPro_v2.js';
      script.charset = 'UTF-8';
      script.onload = () => resolve();
      script.onerror = () => reject(new Error('이니시스 SDK 로드 실패'));
      document.head.appendChild(script);
    });
  }

  private async handleCharge(): Promise<void> {
    if (!this.selectedAmount) {
      this.$message.warning('충전할 금액을 선택해주세요.');
      return;
    }

    this.isCharging = true;
    try {
      // 1. 결제 준비 (P_OID/P_CHKFAKE 등 이니시스 결제창 파라미터 발급)
      const res = await preparePayment({ amount: this.selectedAmount, orderName: '캐쉬 충전' });
      const {
        P_MID, P_OID, P_AMT, P_GOODS, P_TIMESTAMP, P_CHKFAKE, P_NEXT_URL, P_NOTI_URL, P_CLOSE_URL,
      } = res.data;

      // 2. 이니시스 SDK 로드
      await this.loadInicisScript();

      // 3. 결제창 호출 — CARD 결제창 안에 카카오페이 등 간편결제 옵션이 함께 노출되는 것을
      // 실결제 테스트로 확인함(이니시스 PRO 모듈은 PC/모바일뿐 아니라 카드/간편결제도
      // 하나의 통합 결제창으로 제공). 그래서 프론트에서 결제수단을 미리 선택받지 않음.
      //
      // ⚠️ P_DEVICE_TYPE은 일부러 넘기지 않음 — SDK(INIPayPro_v2.js)가 UA로 직접 판별하게 둠.
      // 넘기지 않으면 SDK가 빈 값으로 필드를 만든 뒤 boolMobile 판별 결과로 채운다(공식 데모
      // proDemo.php도 빈 값으로 보냄). 모바일이면 MOBILE(전체 페이지 이동), PC면 WEB(iframe 모달).
      //
      // 한때 'MOBILE' 고정으로 뒀다가 PC에서 모바일 결제창이 떠서 카드사가 앱카드(등록된 스마트폰)
      // 인증을 요구, "카드사에 등록된 OS 및 스마트폰 이외에는 모바일 결제를 이용하실 수 없습니다(2141)"로
      // 결제가 막혔음. 또 우리가 UA를 직접 판별하면 SDK의 boolMobile과 어긋날 수 있는데(예: 안드로이드
      // 태블릿은 UA에 "Mobile"이 없어 SDK는 WEB으로 보지만 단순 정규식은 MOBILE로 봄), 그러면
      // submit() 분기와 보내는 값이 불일치해 같은 문제가 재발함. SDK에 맡기면 구조적으로 일치함.
      const obj = {
        P_MID,
        P_OID,
        P_PAY_TYPE: 'CARD',
        P_IDCCODE: 'Y',
        P_AMT,
        P_GOODS,
        P_UNAME: UserModule.infoName || '구매자',
        P_NEXT_URL,
        P_NOTI_URL,
        P_NOTI: '',
        P_TIMESTAMP,
        P_CHKFAKE,
        P_CLOSE_URL,
        P_CHARSET: 'UTF-8',
      };

      // iOS 앱카드 결제 후 우리 앱으로 복귀시키기 위한 콜백 스킴 — 네이티브 앱(웹뷰) 안에서 iOS로
      // 결제할 때만 필요(manual.inicis.com/pay/pro.html 웹뷰 연동 참고사항, iOS 전용 요구사항).
      // 문서 iOS 섹션은 `app_scheme=...://` 형태로 적혀 있지만 PRO 결제창은 P_RESERVED를 JSON으로
      // 받는다 — raw 형태로 보냈더니 "P_RESERVED 데이터 세팅이 잘못되었습니다"로 결제창이 막혔음.
      if (isIOS() && isNativeApp()) {
        (obj as any).P_RESERVED = JSON.stringify({ app_scheme: `${APP_SCHEME}://` });
      }

      (window as any).INIPayPro.requestPayment(obj);
    } catch (error: any) {
      const errorMsg = error?.response?.data?.message || error?.message || '결제 요청에 실패했습니다.';
      this.$message.error(errorMsg);
      console.error('결제 요청 실패:', error);
      this.isCharging = false;
    }
  }
}
</script>

<style scoped>
/* Styles are in style.css */
</style>
