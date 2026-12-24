<template>
  <div class="content billing-result-page">
    <div class="result-container">
      <template v-if="isCharging">
        <div class="result-icon charging">
          <i class="el-icon-loading"></i>
        </div>
        <h2 class="result-title">첫 회비를 결제하고 있습니다</h2>
        <p class="result-message">잠시만 기다려주세요. 창을 닫지 말아주세요.</p>
      </template>

      <template v-else-if="isSuccess">
        <div class="result-icon success">
          <i class="el-icon-circle-check"></i>
        </div>
        <h2 class="result-title">정기결제 등록 완료!</h2>
        <p class="result-message">
          <strong>{{ teamName }}</strong> 팀 첫 회비 <strong>{{ formatCurrency(amount) }}원</strong>이
          결제되었습니다.
        </p>
      </template>

      <template v-else>
        <div class="result-icon fail">
          <i class="el-icon-circle-close"></i>
        </div>
        <h2 class="result-title">정기결제 등록 실패</h2>
        <p class="result-message">{{ message || '정기결제 등록 처리 중 오류가 발생했습니다.' }}</p>
      </template>

      <div v-if="!isCharging" class="result-actions">
        <button v-if="canRetry" class="submit-button" @click="runFirstCharge">
          다시 시도하기
        </button>
        <button
          :class="['submit-button', { secondary: canRetry }]"
          @click="$router.push('/team-fee-manage')"
        >
          정기결제 관리로
        </button>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';
import { chargeFirstMonth } from '@/api/teamFee';

@Component({
  name: 'BillingResult',
})
export default class BillingResult extends Vue {
  private isSuccess = false;

  private isCharging = false;

  private canRetry = false;

  private amount = 0;

  private teamName = '';

  private message = '';

  // 이니시스에서 돌아오면 빌키만 발급된 상태다. 첫 달 청구는 매뉴얼 요구사항에 따라
  // 분리돼 있어서(returnUrl에서 하면 새로고침 시 중복결제) 여기서 따로 호출한다.
  // 서버가 이번 달 결제 이력을 보고 중복 청구를 막으므로 새로고침해도 안전하다.
  created(): void {
    this.amount = Number(this.$route.query.amount || 0);
    this.teamName = decodeURIComponent(String(this.$route.query.teamName || ''));
    this.message = decodeURIComponent(String(this.$route.query.message || ''));

    if (this.$route.query.success === 'true') {
      this.runFirstCharge();
    }
  }

  private async runFirstCharge(): Promise<void> {
    this.isCharging = true;
    this.canRetry = false;
    try {
      const res = await chargeFirstMonth();
      this.isSuccess = res.data.success;
      this.message = res.data.message || '';
      if (res.data.amount) this.amount = res.data.amount;
      if (res.data.teamName) this.teamName = res.data.teamName;
      this.canRetry = !this.isSuccess;
    } catch (error: any) {
      this.isSuccess = false;
      this.message = error?.response?.data?.message || '첫 회비 결제 처리 중 오류가 발생했습니다.';
      this.canRetry = true;
    } finally {
      this.isCharging = false;
    }
  }

  private formatCurrency(value: number): string {
    return value.toLocaleString('ko-KR');
  }
}
</script>

<style scoped>
.billing-result-page {
  padding: 40px 20px;
  text-align: center;
}

.result-icon {
  font-size: 56px;
  margin-bottom: 20px;
}

.result-icon.success {
  color: #061da1;
}

.result-icon.fail {
  color: #ff4d4f;
}

.result-icon.charging {
  color: #061da1;
}

.result-title {
  font-size: 21px;
  font-weight: 700;
  color: #1a1a1a;
  margin-bottom: 12px;
}

.result-message {
  font-size: 17px;
  color: #666;
  line-height: 1.7;
  margin-bottom: 32px;
}

.result-actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.submit-button {
  width: 100%;
  padding: 14px;
  border: none;
  border-radius: 8px;
  background: #061da1;
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  cursor: pointer;
}

.submit-button.secondary {
  background: #f0f1f5;
  color: #555;
}
</style>
