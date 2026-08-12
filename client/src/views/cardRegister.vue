<template>
  <div class="content card-register-page">
    <div class="form-container">
      <h3 class="section-title">{{ teamName }} 팀 가입을 위해<br>정기결제 카드를 등록해주세요</h3>

      <div class="fee-info-box" v-if="!isLoading">
        <div class="fee-info-label">월 회비</div>
        <div class="fee-info-amount">{{ formatCurrency(monthlyFee) }}원</div>
      </div>

      <p class="notice-text">
        카드 등록 시 오늘 날짜로 첫 회비가 즉시 결제되며, 이후 매월 같은 날짜에 등록하신 카드로
        자동 청구됩니다. 회비 결제에 실패하면 리그 경기 신청 등 팀 이용이 제한될 수 있습니다.
      </p>

      <button
        class="submit-button"
        :disabled="isLoading || isRegistering"
        @click="handleRegisterCard"
      >
        <i v-if="isRegistering" class="el-icon-loading"></i>
        {{ isRegistering ? '처리 중...' : '카드 등록하기' }}
      </button>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { prepareBillingAuth } from '@/api/teamFee';

@Component({
  name: 'CardRegister',
})
export default class CardRegister extends Vue {
  private teamUid = '';

  private teamName = '';

  private monthlyFee = 0;

  private customerKey = '';

  private isLoading = true;

  private isRegistering = false;

  async created(): Promise<void> {
    this.teamUid = String(this.$route.query.teamUid || '');
    if (!this.teamUid) {
      this.$message.error('잘못된 접근입니다.');
      this.$router.back();
      return;
    }
    await this.loadPrepare();
  }

  private async loadPrepare(): Promise<void> {
    this.isLoading = true;
    try {
      const res = await prepareBillingAuth({ teamUid: this.teamUid });
      this.teamName = res.data.teamName;
      this.monthlyFee = res.data.monthlyFee;
      this.customerKey = res.data.customerKey;
    } catch (error: any) {
      const msg = error?.response?.data?.message || '팀 정보를 불러오지 못했습니다.';
      this.$message.error(msg);
      this.$router.back();
    } finally {
      this.isLoading = false;
    }
  }

  private formatCurrency(value: number): string {
    return value.toLocaleString('ko-KR');
  }

  private loadTossScript(): Promise<void> {
    return new Promise((resolve, reject) => {
      if ((window as any).TossPayments) {
        resolve();
        return;
      }
      const script = document.createElement('script');
      script.src = 'https://js.tosspayments.com/v1/payment';
      script.onload = () => resolve();
      script.onerror = () => reject(new Error('Toss SDK 로드 실패'));
      document.head.appendChild(script);
    });
  }

  private async handleRegisterCard(): Promise<void> {
    this.isRegistering = true;
    try {
      await this.loadTossScript();

      const tossKey = process.env.VUE_APP_TOSS_KEY as string;
      const tossPayments = (window as any).TossPayments(tossKey);

      const origin = window.location.origin;
      const successUrl = `${origin}/billing-result?teamUid=${this.teamUid}`;
      const failUrl = `${origin}/billing-result?teamUid=${this.teamUid}&fail=true`;

      await tossPayments.requestBillingAuth('카드', {
        customerKey: this.customerKey,
        successUrl,
        failUrl,
      });
    } catch (error: any) {
      if (error?.code === 'USER_CANCEL') {
        this.$message.info('카드 등록을 취소하셨습니다.');
      } else {
        const errorMsg = error?.response?.data?.message || error?.message || '카드 등록 요청에 실패했습니다.';
        this.$message.error(errorMsg);
      }
      this.isRegistering = false;
    }
  }
}
</script>

<style scoped>
.card-register-page {
  padding: 20px;
}

.section-title {
  font-size: 18px;
  font-weight: 700;
  color: #1a1a1a;
  line-height: 1.5;
  margin: 8px 0 24px;
}

.fee-info-box {
  background: linear-gradient(135deg, #0a24a0 0%, #1230b8 100%);
  border-radius: 12px;
  padding: 20px;
  color: #fff;
  margin-bottom: 20px;
  text-align: center;
}

.fee-info-label {
  font-size: 13px;
  opacity: 0.85;
  margin-bottom: 6px;
}

.fee-info-amount {
  font-size: 28px;
  font-weight: 700;
}

.notice-text {
  font-size: 12px;
  color: #888;
  line-height: 1.7;
  background: #f7f8fa;
  border-radius: 8px;
  padding: 12px 14px;
  margin-bottom: 28px;
}

.submit-button {
  width: 100%;
  padding: 14px;
  border: none;
  border-radius: 8px;
  background: #061da1;
  color: #fff;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
}

.submit-button:disabled {
  background: #ccc;
  cursor: not-allowed;
}
</style>
