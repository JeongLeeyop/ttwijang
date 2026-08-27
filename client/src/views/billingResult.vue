<template>
  <div class="content billing-result-page">
    <div class="result-container">
      <template v-if="isSuccess">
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

      <div class="result-actions">
        <button class="submit-button" @click="$router.push('/mypage')">
          마이페이지로
        </button>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';

@Component({
  name: 'BillingResult',
})
export default class BillingResult extends Vue {
  private isSuccess = false;

  private amount = 0;

  private teamName = '';

  private message = '';

  created(): void {
    this.isSuccess = this.$route.query.success === 'true';
    this.amount = Number(this.$route.query.amount || 0);
    this.teamName = decodeURIComponent(String(this.$route.query.teamName || ''));
    this.message = decodeURIComponent(String(this.$route.query.message || ''));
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

.result-title {
  font-size: 19px;
  font-weight: 700;
  color: #1a1a1a;
  margin-bottom: 12px;
}

.result-message {
  font-size: 14px;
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
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
}
</style>
