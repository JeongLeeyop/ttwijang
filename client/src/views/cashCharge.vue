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

      <div class="payment-section">
        <label class="section-label">결제 방법</label>
        <div class="payment-methods">
          <button
            :class="['payment-button', { active: paymentMethod === 'CARD' }]"
            @click="paymentMethod = 'CARD'"
          >
            신용카드
          </button>
          <button
            :class="['payment-button', { active: paymentMethod === 'KAKAOPAY' }]"
            @click="paymentMethod = 'KAKAOPAY'"
          >
            카카오페이
          </button>
        </div>
      </div>

      <button
        class="submit-button"
        :disabled="!selectedAmount || !paymentMethod || isCharging"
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

  private paymentMethod = '';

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

  /**
   * INIPayPro.requestPayment()가 내부적으로 여는 결제 팝업 위치를 이니시스 문서로는
   * 제어할 방법이 없어(공식 문서에 팝업 좌표 관련 파라미터가 없음), window.open을
   * 한 번만 가로채 화면 정중앙으로 옮기고 즉시 원상복구하는 방식으로 처리함.
   */
  private openCenteredPopup(): void {
    const originalOpen = window.open;
    window.open = (...args: Parameters<typeof window.open>): Window | null => {
      window.open = originalOpen;
      const popup = originalOpen.apply(window, args);
      if (popup) {
        try {
          const width = popup.outerWidth || 500;
          const height = popup.outerHeight || 700;
          const left = window.screenX + (window.outerWidth - width) / 2;
          const top = window.screenY + (window.outerHeight - height) / 2;
          popup.moveTo(Math.max(left, 0), Math.max(top, 0));
        } catch (e) {
          // 팝업 위치 조정 실패해도 결제 자체는 정상 진행되어야 하므로 무시
        }
      }
      return popup;
    };
  }

  private async handleCharge(): Promise<void> {
    if (!this.selectedAmount) {
      this.$message.warning('충전할 금액을 선택해주세요.');
      return;
    }

    if (!this.paymentMethod) {
      this.$message.warning('결제 방법을 선택해주세요.');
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

      const isMobile = /Mobi|Android|iPhone|iPad/i.test(navigator.userAgent);

      // 3. 결제창 호출 — 카카오페이는 P_PAY_TYPE 값이 아니라 P_RESERVED.d_easypay(간편결제 다이렉트
      // 호출 코드)로 지정하는 게 맞다고 문서로 확인됨. 다만 실제 코드값 표는 문서 페이지 내
      // 클릭해야 열리는 팝업(#popup_90)에 있어 아직 확보 못함 — 확보 전까지는 CARD 결제창만 뜸.
      // TODO: 카카오페이 등 간편결제 코드값 확보되면 paymentMethod==='KAKAOPAY'일 때
      // P_RESERVED: JSON.stringify({ d_easypay: '<code>' }) 추가 필요.
      const obj = {
        P_MID,
        P_OID,
        P_PAY_TYPE: 'CARD',
        P_DEVICE_TYPE: isMobile ? 'MOBILE' : 'WEB',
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

      this.openCenteredPopup();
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
